import type {GridShape} from "../../render/isosurface";
import type {
    FieldResult,
    OrbitalChannel,
    OrbitalLevel,
    OrbitalsResult,
    OrbitalTarget,
    SessionState
} from "../session/messages";
import {MAX_SHOWN, type OrbitalChoice, type OrbitalScope} from "../models/OrbitalModel";

/** Electronvolts in a hartree. */
export const EV_PER_HARTREE = 27.211386;

/** Orbitals whose energies differ by less than this, in hartree, are drawn as one shared level. */
const DEGENERATE = 1e-4;

export function toEv(hartree: number): number {
  return hartree * EV_PER_HARTREE;
}

/** Position of the orbital nearest the gap: the HOMO if present, else the LUMO, else the nearest to either. */
export function nearestToGap(orbitals: readonly { offset: number; occupied: boolean }[]): number {
  const away = (orbital: { offset: number; occupied: boolean }) => (orbital.occupied ? -orbital.offset : orbital.offset - 1);
  let best = 0;
  orbitals.forEach((orbital, at) => {
    if (away(orbital) < away(orbitals[best] as { offset: number; occupied: boolean })) {
      best = at;
    }
  });
  return best;
}

/** Where an orbital is in energy: how high, and how far from the gap. */
export interface EnergyPlace {
  energyEv: number;
  occupied: boolean;
  /** Distance from the gap in electronvolts, below the HOMO if occupied and above the LUMO if not; never negative. */
  fromGapEv: number;
}

/**
 * Where an orbital is in energy.
 *
 * @param levels the orbitals of a set, lowest energy first
 * @param homo index of the highest occupied, or -1 if none
 */
export function energyPlace(levels: readonly { energy: number }[], homo: number, index: number): EnergyPlace {
  const energyEv = toEv(levels[index]?.energy ?? 0);
  const occupied = index <= homo;
  const homoEv = homo >= 0 ? toEv(levels[homo]?.energy ?? 0) : energyEv;
  const lumoEv = levels[homo + 1] ? toEv(levels[homo + 1]?.energy ?? 0) : homoEv;
  return { energyEv, occupied, fromGapEv: Math.max(0, occupied ? homoEv - energyEv : energyEv - lumoEv) };
}

/** A field that has arrived, ready to make a surface of. */
export interface DecodedField {
  values: Float32Array;
  shape: GridShape;
}

/** A field's values and grid, or null if it has none or they do not match the grid size. */
export function decodeField(field: FieldResult): DecodedField | null {
  if (!decoded.has(field)) {
    decoded.set(field, decode(field));
  }
  return decoded.get(field) ?? null;
}

/** Decoded fields, so that parts of the page drawing one field decode it once. */
const decoded = new WeakMap<FieldResult, DecodedField | null>();

function decode(field: FieldResult): DecodedField | null {
  if (field.status !== "complete" || field.values === null || field.grid === null) {
    return null;
  }

  const values = decodeFloats(field.values, field.grid.nx * field.grid.ny * field.grid.nz);
  return values ? { values, shape: field.grid } : null;
}

/**
 * Decodes little-endian 32-bit floats from base64.
 *
 * @param count the expected number of values
 * @returns the values, or null if there are not that many
 */
export function decodeFloats(base64: string, count: number): Float32Array | null {
  const text = atob(base64);
  if (Math.floor(text.length / 4) !== count) {
    return null;
  }

  const bytes = new DataView(new ArrayBuffer(text.length));
  for (let i = 0; i < text.length; i++) {
    bytes.setUint8(i, text.charCodeAt(i));
  }
  const values = new Float32Array(count);
  for (let i = 0; i < count; i++) {
    values[i] = bytes.getFloat32(i * 4, true);
  }
  return values;
}

/**
 * The orbitals nearest the gap, which matter for reactions, in energy order.
 *
 * @param around how many orbitals to keep each side of the gap
 */
export function nearGap<T extends { index: number }>(levels: readonly T[], homo: number, around: number): T[] {
  return levels.filter((level) => level.index > homo - around && level.index <= homo + around);
}

/** An orbital placed on the diagram. */
export interface PlacedLevel extends OrbitalLevel {
  /** Zero-based position among the orbitals at this energy. */
  column: number;
  /** How many orbitals share this energy and so share the width. */
  columns: number;
}

/** Gives orbitals of the same energy a column each so their lines sit side by side; `levels` are lowest energy first. */
export function place(levels: readonly OrbitalLevel[]): PlacedLevel[] {
  const placed: PlacedLevel[] = [];
  let start = 0;
  while (start < levels.length) {
    let end = start + 1;
    while (end < levels.length && Math.abs((levels[end] as OrbitalLevel).energy - (levels[start] as OrbitalLevel).energy) < DEGENERATE) {
      end++;
    }
    for (let i = start; i < end; i++) {
      placed.push({ ...(levels[i] as OrbitalLevel), column: i - start, columns: end - start });
    }
    start = end;
  }
  return placed;
}

/** The chemist's name for an orbital at an offset from the HOMO: HOMO, LUMO, HOMO−1 and so on. */
export function nameAt(offset: number): string {
  if (offset <= 0) {
    return offset === 0 ? "HOMO" : `HOMO−${-offset}`;
  }
  return offset === 1 ? "LUMO" : `LUMO+${offset - 1}`;
}

/** The chemist's name for an orbital; `homo` is the index of the highest occupied, or -1 if none. */
export function nameOf(index: number, homo: number): string {
  return nameAt(index - homo);
}

/**
 * The atoms standing for the molecules to calculate each on its own: none for everything together, every molecule for each, or the chosen
 * one, falling back to everything together if the session no longer has it.
 */
export function fragmentsFor(scope: OrbitalScope, state: SessionState | null): string[] {
  if (state === null || scope.kind === "all") {
    return [];
  }
  if (scope.kind === "each") {
    return state.fragments.map((fragment) => fragment.atoms[0]).filter((atom): atom is string => atom !== undefined);
  }
  return state.atoms.some((atom) => atom.id === scope.atom) ? [scope.atom] : [];
}

/** An orbital by its place relative to the gap, which is how a choice is made. */
export function choiceOf(channel: Pick<OrbitalChannel, "spin" | "homo">, index: number): OrbitalChoice {
  return { spin: channel.spin, offset: index - (channel.homo ?? -1) };
}

/** The direction orbitals are counted from a choice: away from the gap, down from the HOMO and up from the LUMO. */
function outward(choice: OrbitalChoice): 1 | -1 {
  return choice.offset <= 0 ? -1 : 1;
}

/**
 * Whether an orbital is one of those drawn.
 *
 * @param count how many are drawn, counted outward from the choice, or null for up to {@link MAX_SHOWN}
 */
export function covers(choice: OrbitalChoice | null, count: number | null, place: OrbitalChoice): boolean {
  if (choice === null) {
    return false;
  }
  // the frontier is as many either side of the gap as are drawn, in every set
  if (choice.frontier) {
    const each = Math.min(count ?? MAX_SHOWN, MAX_SHOWN);
    return place.offset <= 0 ? -place.offset < each : place.offset - 1 < each;
  }
  if (choice.spin !== place.spin) {
    return false;
  }
  const away = (place.offset - choice.offset) * outward(choice);
  return away >= 0 && away < Math.min(count ?? MAX_SHOWN, MAX_SHOWN);
}

/** Which orbitals a slice plane shows: the HOMO and below, the LUMO and above, or both. */
export type OrbitalSliceKind = "homo" | "lumo" | "frontier";

export function isOrbitalSlice(field: string): field is OrbitalSliceKind {
  return field === "homo" || field === "lumo" || field === "frontier";
}

/**
 * Finds the orbitals a slice plane shows in every set and molecule, counted from the gap on its side.
 *
 * @param count how many per side, or null for up to {@link MAX_SHOWN}
 */
export function sliceTargets(result: OrbitalsResult, kind: OrbitalSliceKind, count: number | null): OrbitalTarget[] {
  if (kind === "frontier") {
    return resolveTargets(result, { spin: result.channels[0]?.spin ?? "restricted", offset: 0, frontier: true }, count);
  }
  const offset = kind === "homo" ? 0 : 1;
  return [...new Set(result.channels.map((channel) => channel.spin))].flatMap((spin) => resolveTargets(result, { spin, offset }, count));
}

/**
 * Finds the orbitals a choice names in each molecule, with those beyond it if more than one is drawn; a molecule lacking the spin set or
 * enough orbitals is left out.
 *
 * @param count how many are drawn, counted outward from the choice, or null for up to {@link MAX_SHOWN}
 * @returns the targets, those of each molecule together
 */
export function resolveTargets(result: OrbitalsResult, choice: OrbitalChoice, count: number | null = 1): OrbitalTarget[] {
  // the frontier is the HOMO and those below it and the LUMO and those above it, in every set, which are two choices of each
  if (choice.frontier) {
    const spins = [...new Set(result.channels.map((channel) => channel.spin))];
    return spins.flatMap((spin) => [0, 1].flatMap((offset) => resolveTargets(result, { spin, offset }, count)));
  }

  const targets: OrbitalTarget[] = [];
  for (const channel of result.channels) {
    if (channel.spin !== choice.spin) {
      continue;
    }
    for (let step = 0; step < Math.min(count ?? MAX_SHOWN, MAX_SHOWN); step++) {
      const orbital = (channel.homo ?? -1) + choice.offset + step * outward(choice);
      if (orbital >= 0 && orbital < channel.levels.length) {
        targets.push({ fragment: channel.fragment, spin: channel.spin, orbital });
      }
    }
  }
  return targets;
}

/** Whether a result answers the request for that kind and those molecules, and not an earlier one. */
export function answers(result: OrbitalsResult | null, kind: string, fragments: readonly string[]): result is OrbitalsResult {
  return result !== null && result.requested === kind && result.fragments.length === fragments.length && result.fragments.every((atom, i) => atom === fragments[i]);
}

/** The fields of the wanted orbitals that belong to the session as it is now, which are the ones that can be drawn. */
export function fieldsFor(fields: readonly FieldResult[], targets: readonly OrbitalTarget[], state: SessionState | null): FieldResult[] {
  if (state === null) {
    return [];
  }
  return targets.flatMap((target) => {
    const found = fields.find(
      (field) =>
        field.session_id === state.session_id && field.version === state.version && field.fragment === target.fragment && field.spin === target.spin && field.orbital === target.orbital,
    );
    return found ? [found] : [];
  });
}

/** The frontier orbitals of one molecule, in hartree. */
export interface Frontier {
  /** An atom of the molecule, or null if the orbitals are of the session calculated as one. */
  fragment: string | null;
  /** Energy of the highest occupied orbital. */
  homo: number;
  /** Energy of the lowest empty orbital. */
  lumo: number;
}

/**
 * The frontier orbitals of each molecule in order of first appearance: the highest occupied in either spin and the lowest empty in either;
 * a molecule lacking either is left out.
 */
export function frontiers(channels: readonly OrbitalChannel[]): Frontier[] {
  const order: (string | null)[] = [];
  for (const channel of channels) {
    if (!order.includes(channel.fragment)) {
      order.push(channel.fragment);
    }
  }

  return order.flatMap((fragment) => {
    const own = channels.filter((channel) => channel.fragment === fragment);
    const filled = own.flatMap((channel) => (channel.homo === null ? [] : [(channel.levels[channel.homo] as OrbitalLevel).energy]));
    const empty = own.flatMap((channel) => {
      const next = channel.levels[(channel.homo ?? -1) + 1];
      return next ? [next.energy] : [];
    });
    return filled.length > 0 && empty.length > 0 ? [{ fragment, homo: Math.max(...filled), lumo: Math.min(...empty) }] : [];
  });
}

/**
 * The energy in hartree of moving an electron from each molecule's HOMO to each other's LUMO, which is the gap that matters for the first
 * donating to the second; null for a molecule with itself.
 */
export function frontierGaps(all: readonly Frontier[]): (number | null)[][] {
  return all.map((donor, i) => all.map((acceptor, j) => (i === j ? null : acceptor.lumo - donor.homo)));
}

/** The donor and acceptor indices of the smallest gap, or null if there is no pair. */
export function smallestGap(gaps: readonly (number | null)[][]): [number, number] | null {
  let best: [number, number] | null = null;
  gaps.forEach((row, i) =>
    row.forEach((gap, j) => {
      const found = best === null ? null : gaps[best[0]]?.[best[1]];
      if (gap !== null && (found === null || found === undefined || gap < found)) {
        best = [i, j];
      }
    }),
  );
  return best;
}

/**
 * Smooths orbital energies into a curve of equal-width bells so clusters and gaps show; its area is the orbital count if the range covers them.
 *
 * @param energies in any one unit
 * @param width standard deviation of each bell, in the same unit
 * @param points evenly spaced from `from` to `to`
 */
export function densityOfStates(energies: readonly number[], width: number, from: number, to: number, points: number): { x: number; y: number }[] {
  const scale = 1 / (width * Math.sqrt(2 * Math.PI));
  return Array.from({ length: points }, (_, i) => {
    const x = from + ((to - from) * i) / Math.max(1, points - 1);
    return { x, y: energies.reduce((sum, energy) => sum + scale * Math.exp(-0.5 * ((x - energy) / width) ** 2), 0) };
  });
}

/** Masses from the largest down, with the running share of the whole, which choosing a share looks up. */
interface Cumulative {
  masses: Float64Array;
  /** Share of the whole held by the points up to and including each, from 0 to 1. */
  share: Float64Array;
}

const cumulatives = new WeakMap<object, Cumulative>();

/**
 * Finds the level whose surface, where mass is at least the level, holds the share of the whole; a bigger share is a smaller level.
 *
 * @param mass non-negative amount at each grid point, such as a probability density
 * @param share from 0 to 1
 * @returns the level, or zero if there is no mass anywhere
 */
export function massLevel(mass: ArrayLike<number>, share: number): number {
  let held = cumulatives.get(mass);
  if (!held) {
    const masses = Float64Array.from(mass).sort().reverse();
    const running = new Float64Array(masses.length);
    let total = 0;
    for (const each of masses) {
      total += each;
    }
    let sum = 0;
    for (let at = 0; at < masses.length; at++) {
      sum += masses[at] as number;
      running[at] = total > 0 ? sum / total : 0;
    }
    held = { masses, share: running };
    cumulatives.set(mass, held);
  }

  const { masses, share: running } = held;
  if (running.length === 0 || (running[running.length - 1] as number) <= 0) {
    return 0;
  }
  // the first point at which the running share reaches the share asked for
  let low = 0;
  let high = running.length - 1;
  while (low < high) {
    const middle = (low + high) >> 1;
    if ((running[middle] as number) >= share) {
      high = middle;
    } else {
      low = middle + 1;
    }
  }
  return masses[low] as number;
}

/** The squared amplitude of each orbital, which is its probability at each point. */
const squares = new WeakMap<Float32Array, Float64Array>();

/**
 * Finds the amplitude whose surface holds the share of the orbital's probability (squared amplitude); a bigger share is a smaller amplitude.
 *
 * @param share from 0 to 1
 * @returns the amplitude, or zero if the orbital is zero everywhere
 */
export function amplitudeForShare(values: Float32Array, share: number): number {
  let probability = squares.get(values);
  if (!probability) {
    probability = Float64Array.from(values, (value) => value * value);
    squares.set(values, probability);
  }
  return Math.sqrt(massLevel(probability, share));
}

/**
 * The share of the orbital's squared amplitude held where its amplitude is at least each value; a bigger value holds less.
 *
 * @param levels values in increasing order
 * @returns the share from 0 to 1 at each
 */
export function enclosedShare(values: Float32Array, levels: readonly number[]): number[] {
  // each point counts towards every level up to its own amplitude, so it is added once at the highest such level and summed down
  const at = new Array<number>(levels.length).fill(0);
  let total = 0;
  for (const value of values) {
    const weight = value * value;
    total += weight;
    const amplitude = Math.abs(value);
    let low = 0;
    let high = levels.length;
    while (low < high) {
      const middle = (low + high) >> 1;
      if ((levels[middle] as number) <= amplitude) {
        low = middle + 1;
      } else {
        high = middle;
      }
    }
    // low is how many levels the amplitude reaches, and the last of them is index low - 1
    if (low > 0) {
      at[low - 1] = (at[low - 1] as number) + weight;
    }
  }

  const share = new Array<number>(levels.length).fill(0);
  let running = 0;
  for (let i = levels.length - 1; i >= 0; i--) {
    running += at[i] as number;
    share[i] = total > 0 ? running / total : 0;
  }
  return share;
}

/** An orbital ready to be drawn. */
export interface DrawnOrbital {
  /** Its values on a grid. */
  field: DecodedField;
  /** Pi share, or null if the atoms are not flat enough for sigma or pi. */
  pi: number | null;
  /** Whether it holds electrons, so merging does not mix filled with empty. */
  occupied: boolean;
  /** Place relative to the gap: zero for the HOMO, one for the LUMO, minus one for the orbital below the HOMO. */
  offset: number;
  /** Which spin set it is of, telling a spin-up orbital from a spin-down one of the same type. */
  spin: "restricted" | "alpha" | "beta";
  /** Distance from the gap in electronvolts, which colours it by energy. */
  fromGapEv: number;
  /** Electrons it counts for when merged into one probability: its occupancy, or one if empty. */
  weight: number;
}

/** The wanted orbitals whose values have arrived for the session as it is now, each with its pi share. */
export function drawnOrbitals(result: OrbitalsResult, targets: readonly OrbitalTarget[], fields: readonly FieldResult[], state: SessionState | null): DrawnOrbital[] {
  return targets.flatMap((target) => {
    const decoded = fieldsFor(fields, [target], state).flatMap((field) => decodeField(field) ?? []);
    const channel = result.channels.find((each) => each.fragment === target.fragment && each.spin === target.spin);
    const level = channel?.levels[target.orbital];
    const fromGapEv = channel ? energyPlace(channel.levels, channel.homo ?? -1, target.orbital).fromGapEv : 0;
    return decoded.map((field) => ({ field, pi: level?.pi ?? null, occupied: level !== undefined && level.occupancy > 0, offset: target.orbital - (channel?.homo ?? -1), spin: target.spin, fromGapEv, weight: level && level.occupancy > 0 ? level.occupancy : 1 }));
  });
}
