import {Color} from "three";
import {diverging} from "../../render/scale";
import type {EspResult} from "../session/messages";
import {KCAL_PER_HARTREE} from "./forceArrows";
import {fieldSurface, sampleGrid} from "./gridField";
import {type DecodedField, decodeFloats} from "./orbitals";
import type {Surface} from "../../render/isosurface";

/** The density and electrostatic potential on one grid. */
export interface DecodedEsp extends DecodedField {
  /** In hartree per elementary charge; NaN where not found. */
  potential: Float32Array;
}

/** What each field decoded to. */
const decoded = new WeakMap<EspResult, DecodedEsp | null>();

/** Decodes a field's density and potential; null if it is not of the potential or the data does not match the grid size. */
export function decodeEsp(field: EspResult): DecodedEsp | null {
  if (!decoded.has(field)) {
    decoded.set(field, decode(field));
  }
  return decoded.get(field) ?? null;
}

function decode(field: EspResult): DecodedEsp | null {
  if (field.status !== "complete" || field.density === null || field.potential === null || field.grid === null) {
    return null;
  }

  const count = field.grid.nx * field.grid.ny * field.grid.nz;
  const density = decodeFloats(field.density, count);
  const potential = decodeFloats(field.potential, count);
  return density && potential ? { values: density, potential, shape: field.grid } : null;
}

/** The least colour range magnitude, in hartree per elementary charge, so a nearly uniform potential does not look strong. */
export const LEAST_LIMIT = 0.005;

/** A surface of the electron density with the potential at each vertex. */
export interface EspSurface {
  surface: Surface;
  /** In hartree per elementary charge; NaN where there was none to read. */
  values: Float32Array;
  /** The magnitude of the strongest colour when the range is left to the data, in hartree per elementary charge. */
  limit: number;
}

/** The last surface made of each field, reused while the same isovalue is asked for. */
const surfaces = new WeakMap<DecodedEsp, { isovalue: number; made: EspSurface }>();

/** Finds the density surface at `isovalue` (electrons/bohr³) and the potential on it. */
export function espSurface(esp: DecodedEsp, isovalue: number): EspSurface {
  const held = surfaces.get(esp);
  if (held && held.isovalue === isovalue) {
    return held.made;
  }

  const surface = fieldSurface(esp, isovalue);
  const values = new Float32Array(surface.positions.length / 3);
  for (let v = 0; v < values.length; v++) {
    values[v] = sampleGrid(esp.potential, esp.shape, surface.positions[v * 3] as number, surface.positions[v * 3 + 1] as number, surface.positions[v * 3 + 2] as number);
  }

  const made = { surface, values, limit: autoLimit(values) };
  surfaces.set(esp, { isovalue, made });
  return made;
}

/** The magnitude nine tenths of the vertices are within, so a few spikes near the atoms do not wash out the rest; at least {@link LEAST_LIMIT}. */
export function autoLimit(values: ArrayLike<number>): number {
  const sizes = Array.from(values, Math.abs).filter((size) => Number.isFinite(size)).sort((a, b) => a - b);
  return Math.max(LEAST_LIMIT, sizes[Math.ceil(sizes.length * 0.9) - 1] ?? 0);
}

/** How many steps the colour scale is cut into. */
const STEPS = 256;

/** The colour of a point with no potential, seen only at the rim. */
const MISSING = new Color("#b8bcc4");

/** The scale as a table. */
const TABLE: Color[] = Array.from({ length: 2 * STEPS + 1 }, (_, i) => new Color(diverging((i - STEPS) / STEPS, 1)));

/** Three numbers (red, green, blue; 0 to 1) per vertex: red where the potential is negative, blue where positive; `limit` is the magnitude of the strongest colour. */
export function vertexColours(values: ArrayLike<number>, limit: number): Float32Array {
  const colours = new Float32Array(values.length * 3);
  for (let v = 0; v < values.length; v++) {
    const value = values[v] as number;
    const colour = Number.isNaN(value) || !(limit > 0) ? MISSING : (TABLE[Math.round((Math.max(-1, Math.min(1, value / limit)) + 1) * STEPS)] as Color);
    colours[v * 3] = colour.r;
    colours[v * 3 + 1] = colour.g;
    colours[v * 3 + 2] = colour.b;
  }
  return colours;
}

/** Converts hartree per elementary charge to kcal/mol per elementary charge. */
export function toKcalPerCharge(hartree: number): number {
  return hartree * KCAL_PER_HARTREE;
}
