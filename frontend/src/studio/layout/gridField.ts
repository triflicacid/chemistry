import {Color} from "three";
import {type GridShape, isosurface, type Surface} from "../../render/isosurface";
import type {ScalarFieldResult} from "../session/messages";
import {type DecodedField, decodeFloats} from "./orbitals";

/** Colour of surface parts with no atom near enough. */
const MISSING = new Color("#b8bcc4");

/** Decoded field, or null if absent or the data does not match the grid size. */
const decodedFields = new WeakMap<ScalarFieldResult, DecodedField | null>();

export function decodeScalarField(field: ScalarFieldResult): DecodedField | null {
  if (!decodedFields.has(field)) {
    const count = field.grid ? field.grid.nx * field.grid.ny * field.grid.nz : 0;
    const values = field.status === "complete" && field.values !== null && field.grid !== null ? decodeFloats(field.values, count) : null;
    decodedFields.set(field, values && field.grid ? { values, shape: field.grid } : null);
  }
  return decodedFields.get(field) ?? null;
}

/** The last surface per field, reused while the same isovalue is requested. */
const fieldSurfaces = new WeakMap<DecodedField, { isovalue: number; made: Surface }>();

/** The surface of a field that is highest inside what it encloses; empty if the field never reaches the isovalue. */
export function fieldSurface(field: DecodedField, isovalue: number): Surface {
  const held = fieldSurfaces.get(field);
  if (held && held.isovalue === isovalue) {
    return held.made;
  }
  const made = isosurface(field.values, field.shape, isovalue);
  fieldSurfaces.set(field, { isovalue, made });
  return made;
}

/** An atom for colouring a surface. */
export interface SurfaceAtom {
  /** In the surface's frame, in angstroms. */
  position: { x: number; y: number; z: number };
  /** Hex. */
  colour: string;
  /** Van der Waals radius, in angstroms. */
  radius: number;
}

/**
 * Colours each vertex by the atom whose van der Waals sphere it is deepest in.
 *
 * @returns RGB per vertex, 0 to 1, three numbers each; grey if there are no atoms
 */
export function nearestAtomColours(surface: Surface, atoms: readonly SurfaceAtom[]): Float32Array {
  const colours = new Float32Array(surface.positions.length);
  const tints = atoms.map((atom) => new Color(atom.colour));
  for (let v = 0; v < surface.positions.length; v += 3) {
    const [x, y, z] = [surface.positions[v] as number, surface.positions[v + 1] as number, surface.positions[v + 2] as number];
    let best = -1;
    let least = Number.POSITIVE_INFINITY;
    for (let a = 0; a < atoms.length; a++) {
      const { position, radius } = atoms[a] as SurfaceAtom;
      const score = (x - position.x) ** 2 + (y - position.y) ** 2 + (z - position.z) ** 2 - radius * radius;
      if (score < least) {
        least = score;
        best = a;
      }
    }
    const tint = tints[best] ?? MISSING;
    colours[v] = tint.r;
    colours[v + 1] = tint.g;
    colours[v + 2] = tint.b;
  }
  return colours;
}

/** The positive and negative parts of a signed field. */
export interface SignedSurfaces {
  /** Above the level. */
  positive: Surface;
  /** Below minus the level. */
  negative: Surface;
}

/** The last surfaces per signed field, reused while the same isovalue is requested. */
const signedSurfaces = new WeakMap<DecodedField, { isovalue: number; made: SignedSurfaces }>();

/** Surfaces round where a signed field is above the isovalue and below minus it. */
export function signedFieldSurfaces(field: DecodedField, isovalue: number): SignedSurfaces {
  const held = signedSurfaces.get(field);
  if (held && held.isovalue === isovalue) {
    return held.made;
  }
  // negating the field turns the negative part into a positive one
  const made = { positive: isosurface(field.values, field.shape, isovalue), negative: isosurface(field.values.map((value) => -value), field.shape, isovalue) };
  signedSurfaces.set(field, { isovalue, made });
  return made;
}

/**
 * Reads a field at a point; NaN if none of the surrounding grid points has a value.
 *
 * @param values x fastest, then y, then z
 */
export function sampleGrid(values: Float32Array, shape: GridShape, x: number, y: number, z: number): number {
  const at = [(x - shape.origin.x) / shape.spacing, (y - shape.origin.y) / shape.spacing, (z - shape.origin.z) / shape.spacing];
  const limits = [shape.nx - 1, shape.ny - 1, shape.nz - 1];
  const low = at.map((each, axis) => Math.min(Math.max(Math.floor(each), 0), (limits[axis] as number) - 1));
  const fraction = at.map((each, axis) => Math.min(Math.max(each - (low[axis] as number), 0), 1));

  let sum = 0;
  let weights = 0;
  for (let corner = 0; corner < 8; corner++) {
    const [di, dj, dk] = [corner & 1, (corner >> 1) & 1, (corner >> 2) & 1];
    const weight =
      (di ? (fraction[0] as number) : 1 - (fraction[0] as number)) * (dj ? (fraction[1] as number) : 1 - (fraction[1] as number)) * (dk ? (fraction[2] as number) : 1 - (fraction[2] as number));
    const value = values[(((low[2] as number) + dk) * shape.ny + (low[1] as number) + dj) * shape.nx + (low[0] as number) + di] ?? Number.NaN;
    if (weight > 0 && !Number.isNaN(value)) {
      sum += weight * value;
      weights += weight;
    }
  }
  return weights > 0 ? sum / weights : Number.NaN;
}
