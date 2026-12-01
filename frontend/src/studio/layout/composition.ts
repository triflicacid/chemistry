import type {Bar} from "../controls/BarChart";
import type {OrbitalChoice} from "../models/OrbitalModel";
import type {OrbitalChannel, OrbitalLevel} from "../session/messages";
import {choiceOf, covers, nameOf} from "./orbitals";

/** The kinds of function an orbital's share is split into, in the server's order. */
export const KINDS = ["s", "p", "d and higher"] as const;

/** How much of an orbital is on each atom, summed over all kinds of function. */
export function atomShares(level: Pick<OrbitalLevel, "weights">): number[] {
  const shares: number[] = [];
  for (let at = 0; at + KINDS.length <= level.weights.length; at += KINDS.length) {
    shares.push(level.weights.slice(at, at + KINDS.length).reduce((sum, weight) => sum + weight, 0));
  }
  return shares;
}

/** An orbital's character: its total weight in s, p and d-and-higher functions, over all atoms. */
export function characterOf(level: Pick<OrbitalLevel, "weights">): number[] {
  const totals = KINDS.map(() => 0);
  level.weights.forEach((weight, i) => {
    totals[i % KINDS.length] = (totals[i % KINDS.length] as number) + weight;
  });
  return totals;
}

/** The effective number of atoms an orbital is on (inverse participation ratio); zero if it is on none. */
export function participation(level: Pick<OrbitalLevel, "weights">): number {
  const shares = atomShares(level);
  const total = shares.reduce((sum, share) => sum + share, 0);
  const squares = shares.reduce((sum, share) => sum + (share / total) ** 2, 0);
  return total > 0 && squares > 0 ? 1 / squares : 0;
}

/** The molecule an orbital is mostly on. */
export interface Dominant {
  /** Index in the molecules list given. */
  molecule: number;
  /** Fraction of the orbital on it, 0 to 1. */
  share: number;
}

/**
 * The molecule most of the orbital is on, or null if there are no molecules or the orbital is on none of them.
 *
 * @param atoms the atoms the orbital's weights are of, in order
 * @param molecules the atoms of each molecule
 */
export function dominantMolecule(level: Pick<OrbitalLevel, "weights">, atoms: readonly string[], molecules: readonly (readonly string[])[]): Dominant | null {
  const shares = atomShares(level);
  const total = shares.reduce((sum, share) => sum + share, 0);
  let best: Dominant | null = null;
  molecules.forEach((own, molecule) => {
    const held = atoms.reduce((sum, atom, i) => sum + (own.includes(atom) ? (shares[i] ?? 0) : 0), 0);
    if (total > 0 && (best === null || held / total > best.share)) {
      best = { molecule, share: held / total };
    }
  });
  return best;
}

/** The spin-up energy less the spin-down energy of one orbital. */
export interface Splitting {
  /** Index within each set, from 0 at the lowest energy. */
  index: number;
  /** In hartree. */
  split: number;
}

/** For each orbital both sets have, the spin-up energy less the spin-down energy; zero for a closed-shell molecule. */
export function spinSplittings(alpha: { levels: readonly OrbitalLevel[] }, beta: { levels: readonly OrbitalLevel[] }): Splitting[] {
  const count = Math.min(alpha.levels.length, beta.levels.length);
  return Array.from({ length: count }, (_, index) => ({ index, split: (alpha.levels[index] as OrbitalLevel).energy - (beta.levels[index] as OrbitalLevel).energy }));
}

export interface LocalisationBars {
  bars: Bar[];
  /** The orbital each bar is of, relative to the gap. */
  choices: Map<string, OrbitalChoice>;
  /** The bars of the orbitals drawn now. */
  picked: Set<string>;
}

/**
 * Makes a bar per orbital of each set showing how many atoms it is spread over.
 *
 * @param channels the sets to make bars of, possibly only those near the gap
 * @param selected null if no orbital is drawn
 * @param count how many orbitals are drawn outward from the chosen one; null for every one
 * @param molecules the atoms of each molecule, to find which holds most of an orbital of everything together
 * @param nameOfMolecule names a molecule from an atom of it
 */
export function localisationBars(
  channels: readonly (Omit<OrbitalChannel, "levels"> & { levels: readonly OrbitalLevel[] })[],
  selected: OrbitalChoice | null,
  count: number | null,
  molecules: readonly (readonly string[])[],
  nameOfMolecule: (atom: string | null) => string | null,
): LocalisationBars {
  const choices = new Map<string, OrbitalChoice>();
  const picked = new Set<string>();
  const bars = channels.flatMap((channel) =>
    channel.levels
      .filter((level) => level.weights.length > 0)
      .map((level): Bar => {
        const key = `${channel.fragment ?? ""}|${channel.spin}|${level.index}`;
        const choice = choiceOf(channel, level.index);
        choices.set(key, choice);
        if (covers(selected, count, choice)) {
          picked.add(key);
        }

        const dominant = channel.fragment === null && molecules.length > 1 ? dominantMolecule(level, channel.atoms, molecules) : null;
        const spin = channel.spin === "alpha" ? "↑ " : channel.spin === "beta" ? "↓ " : "";
        const owner = channel.fragment !== null && channels.length > 1 ? `${nameOfMolecule(channel.fragment) ?? ""} ` : "";
        const where = dominant ? (nameOfMolecule(molecules[dominant.molecule]?.[0] ?? null) ?? "one molecule") : null;
        return {
          key,
          label: `${owner}${spin}${nameOf(level.index, channel.homo ?? -1)}`.trim(),
          parts: [{ name: level.occupancy > 0 ? "filled" : "empty", value: participation(level), slot: level.occupancy > 0 ? 1 : 2 }],
          title: dominant && where ? `${Math.round(dominant.share * 100)}% of it is on ${where}` : undefined,
        };
      }),
  );
  return { bars, choices, picked };
}

/** The sigma and pi share of each orbital, as bars. */
export interface PiBars extends LocalisationBars {
  /** Atoms' distance off their plane for each set that has one, in ångströms. */
  flatness: number[];
}

/**
 * Makes a bar per orbital of each flat set showing its sigma and pi share; a set whose atoms are not flat has no bars.
 *
 * @param channels the sets to make bars of, possibly only those near the gap
 * @param selected null if no orbital is drawn
 * @param count how many orbitals are drawn outward from the chosen one; null for every one
 * @param nameOfMolecule names a molecule from an atom of it
 */
export function piBars(
  channels: readonly (Omit<OrbitalChannel, "levels"> & { levels: readonly OrbitalLevel[] })[],
  selected: OrbitalChoice | null,
  count: number | null,
  nameOfMolecule: (atom: string | null) => string | null,
): PiBars {
  const choices = new Map<string, OrbitalChoice>();
  const picked = new Set<string>();
  const bars = channels.flatMap((channel) =>
    channel.levels.flatMap((level): Bar[] => {
      if (level.pi === null) {
        return [];
      }

      const key = `${channel.fragment ?? ""}|${channel.spin}|${level.index}`;
      const choice = choiceOf(channel, level.index);
      choices.set(key, choice);
      if (covers(selected, count, choice)) {
        picked.add(key);
      }

      const spin = channel.spin === "alpha" ? "↑ " : channel.spin === "beta" ? "↓ " : "";
      const owner = channel.fragment !== null && channels.length > 1 ? `${nameOfMolecule(channel.fragment) ?? ""} ` : "";
      return [
        {
          key,
          label: `${owner}${spin}${nameOf(level.index, channel.homo ?? -1)}`.trim(),
          parts: [
            { name: "σ", value: 1 - level.pi, slot: 1 },
            { name: "π", value: level.pi, slot: 2 },
          ],
        },
      ];
    }),
  );
  return { bars, choices, picked, flatness: channels.flatMap((channel) => (channel.flatness === null ? [] : [channel.flatness])) };
}
