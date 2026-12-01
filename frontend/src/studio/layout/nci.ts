import {Color} from "three";
import {type GridShape, isosurface, type Surface} from "../../render/isosurface";
import type {NciResult} from "../session/messages";
import {sampleGrid} from "./gridField";
import {decodeFloats} from "./orbitals";

/** Density (electrons/bohr³) above which a point is left out. */
export const NCI_CUTOFF = 0.05;

/** Density (electrons/bohr³) at which the colours saturate. */
export const NCI_LIMIT = 0.04;

/** Gradient assigned to left-out points, above any surface level. */
const LEFT_OUT = 100;

/** The gradient and signed density of non-covalent interactions on one grid. */
export interface DecodedNci {
  /** Reduced density gradient (dimensionless). */
  gradient: Float32Array;
  /** Electron density in electrons/bohr³, negative where density is drawn together across the contact. */
  signed: Float32Array;
  shape: GridShape;
}

/** Decoded fields, or null if absent or the data does not match the grid size. */
const decoded = new WeakMap<NciResult, DecodedNci | null>();

export function decodeNci(field: NciResult): DecodedNci | null {
  if (!decoded.has(field)) {
    decoded.set(field, decode(field));
  }
  return decoded.get(field) ?? null;
}

function decode(field: NciResult): DecodedNci | null {
  if (field.status !== "complete" || field.gradient === null || field.signed === null || field.grid === null) {
    return null;
  }

  const count = field.grid.nx * field.grid.ny * field.grid.nz;
  const gradient = decodeFloats(field.gradient, count);
  const signed = decodeFloats(field.signed, count);
  return gradient && signed ? { gradient, signed, shape: field.grid } : null;
}

/** Contact surfaces with the signed density at each vertex. */
export interface NciSurface {
  surface: Surface;
  /** In electrons/bohr³. */
  values: Float32Array;
}

/** The last surface per field, reused while the same level is requested. */
const surfaces = new WeakMap<DecodedNci, { level: number; made: NciSurface }>();

/**
 * Surfaces where the reduced density gradient is below the level, outside cores and bonds, with the signed density on them.
 *
 * @param level reduced density gradient (dimensionless)
 */
export function nciSurface(field: DecodedNci, level: number): NciSurface {
  const held = surfaces.get(field);
  if (held && held.level === level) {
    return held.made;
  }

  // negated so the small gradients end up above the isosurface level, i.e. inside
  const inside = new Float32Array(field.gradient.length);
  for (let at = 0; at < inside.length; at++) {
    inside[at] = Math.abs(field.signed[at] as number) > NCI_CUTOFF ? -LEFT_OUT : -(field.gradient[at] as number);
  }
  const surface = isosurface(inside, field.shape, -level);

  const values = new Float32Array(surface.positions.length / 3);
  for (let v = 0; v < values.length; v++) {
    values[v] = sampleGrid(field.signed, field.shape, surface.positions[v * 3] as number, surface.positions[v * 3 + 1] as number, surface.positions[v * 3 + 2] as number);
  }

  const made = { surface, values };
  surfaces.set(field, { level, made });
  return made;
}

/** Attractive contact, such as a hydrogen bond. */
export const ATTRACTIVE = "#2f6fdb";

/** Weak contact, such as van der Waals. */
export const WEAK = "#3fbf6a";

/** Repulsive contact, such as a steric clash or ring closure. */
export const REPULSIVE = "#e04b3f";

const STOPS = [new Color(ATTRACTIVE), new Color(WEAK), new Color(REPULSIVE)];

/**
 * Blue at -{@link NCI_LIMIT} or below, green at zero, red at {@link NCI_LIMIT} or above.
 *
 * @param value signed density in electrons/bohr³
 * @returns RGB, 0 to 1
 */
export function nciColour(value: number): [number, number, number] {
  const place = (Math.max(-1, Math.min(1, Number.isNaN(value) ? 0 : value / NCI_LIMIT)) + 1) / 2;
  const from = Math.min(Math.floor(place * 2), 1);
  const mixed = (STOPS[from] as Color).clone().lerp(STOPS[from + 1] as Color, place * 2 - from);
  return [mixed.r, mixed.g, mixed.b];
}

/** RGB per vertex, 0 to 1, three numbers each. */
export function nciColours(values: ArrayLike<number>): Float32Array {
  const colours = new Float32Array(values.length * 3);
  for (let v = 0; v < values.length; v++) {
    colours.set(nciColour(values[v] as number), v * 3);
  }
  return colours;
}
