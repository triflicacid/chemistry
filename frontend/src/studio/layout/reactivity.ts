import {Color} from "three";
import type {Surface} from "../../render/isosurface";
import {NEUTRAL_COLOUR} from "../../render/scale";
import {fieldSurface, sampleGrid} from "./gridField";
import type {OrbitalsResult, OrbitalTarget} from "../session/messages";
import type {DecodedField, DrawnOrbital} from "./orbitals";

/** The frontier orbital a reactivity map shows. */
export type FrontierSide = "homo" | "lumo";

/** Strongest colour of a HOMO map. */
export const HOMO_REACTIVITY = "#e8590c";

/** Strongest colour of a LUMO map. */
export const LUMO_REACTIVITY = "#1971c2";

/** Energy window, in hartree, within which a level counts as degenerate with the HOMO or LUMO. */
export const NEAR_DEGENERATE = 0.005;

/** The HOMO or LUMO of each channel plus the orbitals degenerate with it. */
export function frontierTargets(result: OrbitalsResult, side: FrontierSide): OrbitalTarget[] {
  return result.channels.flatMap((channel) => {
    const at = (channel.homo ?? -1) + (side === "homo" ? 0 : 1);
    const frontier = channel.levels[at];
    if (!frontier) {
      return [];
    }
    return channel.levels
      .filter((level) => Math.abs(level.energy - frontier.energy) < NEAR_DEGENERATE)
      .map((level) => ({ fragment: channel.fragment, spin: channel.spin, orbital: level.index }));
  });
}

/** A density surface with a frontier orbital's probability density at each vertex. */
export interface ReactivitySurface {
  surface: Surface;
  /** Probability density in electrons/bohr³, each orbital counting as one electron. */
  values: Float32Array;
  /** Value at which the colours saturate. */
  limit: number;
}

/**
 * The density surface with the frontier orbitals' probability density at each vertex.
 *
 * @param isovalue electrons/bohr³
 * @param orbitals may be on grids other than the density's
 */
export function reactivitySurface(density: DecodedField, isovalue: number, orbitals: readonly DrawnOrbital[]): ReactivitySurface {
  const surface = fieldSurface(density, isovalue);
  const values = probabilityAt(surface, orbitals);
  return { surface, values, limit: strongest(values) };
}

/** Summed probability density (electrons/bohr³) of the orbitals at each vertex. */
function probabilityAt(surface: Surface, orbitals: readonly DrawnOrbital[]): Float32Array {
  const values = new Float32Array(surface.positions.length / 3);
  for (const { field } of orbitals) {
    for (let v = 0; v < values.length; v++) {
      const amplitude = sampleGrid(field.values, field.shape, surface.positions[v * 3] as number, surface.positions[v * 3 + 1] as number, surface.positions[v * 3 + 2] as number);
      values[v] = (values[v] as number) + (Number.isNaN(amplitude) ? 0 : amplitude * amplitude);
    }
  }
  return values;
}

/** A density surface with both HOMO and LUMO probability densities at each vertex. */
export interface DualSurface {
  surface: Surface;
  /** HOMO probability density in electrons/bohr³. */
  homo: Float32Array;
  /** LUMO probability density in electrons/bohr³. */
  lumo: Float32Array;
  /** HOMO value at which its share saturates. */
  homoLimit: number;
  /** LUMO value at which its share saturates. */
  lumoLimit: number;
}

/**
 * The density surface with both frontier orbitals' probability densities at each vertex.
 *
 * @param isovalue electrons/bohr³
 */
export function dualSurface(density: DecodedField, isovalue: number, homo: readonly DrawnOrbital[], lumo: readonly DrawnOrbital[]): DualSurface {
  const surface = fieldSurface(density, isovalue);
  const homoValues = probabilityAt(surface, homo);
  const lumoValues = probabilityAt(surface, lumo);
  return { surface, homo: homoValues, lumo: lumoValues, homoLimit: strongest(homoValues), lumoLimit: strongest(lumoValues) };
}

/**
 * Colours by the LUMO share minus the HOMO share, each normalised to its own limit so the more compact orbital does not dominate;
 * grey where they are equal.
 *
 * @returns RGB per vertex, 0 to 1, three numbers each
 */
export function dualColours(made: DualSurface): Float32Array {
  const none = new Color(NEUTRAL_COLOUR);
  const homo = new Color(HOMO_REACTIVITY);
  const lumo = new Color(LUMO_REACTIVITY);
  const colours = new Float32Array(made.homo.length * 3);
  const mixed = new Color();
  for (let v = 0; v < made.homo.length; v++) {
    const h = made.homoLimit > 0 ? Math.min(1, (made.homo[v] as number) / made.homoLimit) : 0;
    const l = made.lumoLimit > 0 ? Math.min(1, (made.lumo[v] as number) / made.lumoLimit) : 0;
    const difference = l - h;
    mixed.copy(none).lerp(difference > 0 ? lumo : homo, Math.abs(difference));
    colours.set([mixed.r, mixed.g, mixed.b], v * 3);
  }
  return colours;
}

/** A CSS gradient from the HOMO colour through grey to the LUMO colour. */
export function dualGradient(): string {
  return `linear-gradient(to right, ${HOMO_REACTIVITY}, ${NEUTRAL_COLOUR}, ${LUMO_REACTIVITY})`;
}

export function isFrontierMap(field: string): field is "homoMap" | "lumoMap" {
  return field === "homoMap" || field === "lumoMap";
}

/** Sums the orbitals' probability densities (electrons/bohr³) on the first orbital's grid; null if there are none. */
export function reactivityField(orbitals: readonly DrawnOrbital[]): DecodedField | null {
  const first = orbitals[0];
  if (!first) {
    return null;
  }

  const { shape } = first.field;
  const density = new Float32Array(shape.nx * shape.ny * shape.nz);
  for (const { field } of orbitals) {
    const same = field.shape.nx === shape.nx && field.shape.ny === shape.ny && field.shape.nz === shape.nz && field.shape.spacing === shape.spacing;
    for (let k = 0; k < shape.nz; k++) {
      for (let j = 0; j < shape.ny; j++) {
        for (let i = 0; i < shape.nx; i++) {
          const at = (k * shape.ny + j) * shape.nx + i;
          const amplitude = same
            ? (field.values[at] as number)
            : sampleGrid(field.values, field.shape, shape.origin.x + i * shape.spacing, shape.origin.y + j * shape.spacing, shape.origin.z + k * shape.spacing);
          density[at] = (density[at] as number) + (Number.isNaN(amplitude) ? 0 : amplitude * amplitude);
        }
      }
    }
  }
  return { values: density, shape };
}

/** The 95th percentile, so a few spikes do not wash out the rest; zero if empty. Values must be non-negative. */
export function strongest(values: ArrayLike<number>): number {
  const sorted = Array.from(values).sort((a, b) => a - b);
  return sorted[Math.min(sorted.length - 1, Math.ceil(sorted.length * 0.95) - 1)] ?? 0;
}

export function reactivityColour(side: FrontierSide): string {
  return side === "homo" ? HOMO_REACTIVITY : LUMO_REACTIVITY;
}

/** Grey to the orbital's colour, saturating at `limit`; RGB per vertex, 0 to 1, three numbers each. */
export function reactivityColours(values: ArrayLike<number>, limit: number, side: FrontierSide): Float32Array {
  const none = new Color(NEUTRAL_COLOUR);
  const most = new Color(reactivityColour(side));
  const colours = new Float32Array(values.length * 3);
  const mixed = new Color();
  for (let v = 0; v < values.length; v++) {
    mixed.copy(none).lerp(most, limit > 0 ? Math.max(0, Math.min(1, (values[v] as number) / limit)) : 0);
    colours.set([mixed.r, mixed.g, mixed.b], v * 3);
  }
  return colours;
}

export function reactivityGradient(side: FrontierSide): string {
  return `linear-gradient(to right, ${NEUTRAL_COLOUR}, ${reactivityColour(side)})`;
}
