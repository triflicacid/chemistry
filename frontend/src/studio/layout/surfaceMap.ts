import type {Surface} from "../../render/isosurface";
import {NEUTRAL_COLOUR} from "../../render/scale";
import {vertexColours} from "./esp";
import {fieldSurface, sampleGrid} from "./gridField";
import type {DecodedField} from "./orbitals";
import {strongest} from "./reactivity";

/** Violet, to distinguish ELF from density and orbital surfaces. */
export const ELF_COLOUR = "#8f6bd6";

/** A CSS gradient from grey (free-electron-gas ELF) to the ELF colour (fully localised). */
export function elfGradient(): string {
  return `linear-gradient(to right, ${NEUTRAL_COLOUR}, ${ELF_COLOUR})`;
}

/** The colour-scale centre: the vertex median for one-signed fields, or zero where the sign is meaningful. */
export type MapCentre = "median" | "zero";

/** A density surface with another field sampled at each vertex. */
export interface FieldOnSurface {
  surface: Surface;
  /** In the field's own unit; NaN where the field has no value. */
  values: Float32Array;
  /** The value the colours are centred on. */
  centre: number;
  /** Distance from the centre at which the colours saturate. */
  limit: number;
}

/** The last result per density, reused while the same inputs are requested. */
const held = new WeakMap<DecodedField, { isovalue: number; field: DecodedField; about: MapCentre; made: FieldOnSurface }>();

/**
 * The density surface with another field, possibly on a different grid, sampled at its vertices.
 *
 * @param isovalue electrons/bohr³
 */
export function fieldOnSurface(density: DecodedField, isovalue: number, field: DecodedField, about: MapCentre): FieldOnSurface {
  const kept = held.get(density);
  if (kept && kept.isovalue === isovalue && kept.field === field && kept.about === about) {
    return kept.made;
  }

  const surface = fieldSurface(density, isovalue);
  const values = new Float32Array(surface.positions.length / 3);
  for (let v = 0; v < values.length; v++) {
    values[v] = sampleGrid(field.values, field.shape, surface.positions[v * 3] as number, surface.positions[v * 3 + 1] as number, surface.positions[v * 3 + 2] as number);
  }

  // the density falls away on the outer surface, so fields like the Laplacian are one-signed there and a zero-centred scale would be a single
  // colour; the median centre avoids that, and the limit ignores spikes
  const found = Array.from(values).filter((value) => !Number.isNaN(value));
  const centre = about === "zero" ? 0 : median(found);
  const made = { surface, values, centre, limit: strongest(found.map((value) => Math.abs(value - centre))) };
  held.set(density, { isovalue, field, about, made });
  return made;
}

function median(numbers: readonly number[]): number {
  const sorted = [...numbers].sort((a, b) => a - b);
  const middle = Math.floor(sorted.length / 2);
  return sorted.length === 0 ? 0 : sorted.length % 2 === 1 ? (sorted[middle] as number) : ((sorted[middle - 1] as number) + (sorted[middle] as number)) / 2;
}

/** Blue above the scale centre, red below; RGB per vertex, 0 to 1, three numbers each. */
export function fieldOnSurfaceColours(made: FieldOnSurface): Float32Array {
  return vertexColours(Float32Array.from(made.values, (value) => value - made.centre), made.limit);
}
