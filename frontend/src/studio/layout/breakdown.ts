import type {EnergyTerms} from "../session/messages";
import {toKcal} from "./scan";

/** An energy term and the chart colour slot it is drawn in. */
export interface Term {
  key: keyof EnergyTerms;
  name: string;
  slot: 1 | 2 | 3 | 4;
}

/** The parts of an interaction energy, in stacking order. */
export const TERMS: readonly Term[] = [
  { key: "nuclear_nuclear", name: "Nuclear–nuclear", slot: 1 },
  { key: "nuclear_electron", name: "Nuclear–electron", slot: 2 },
  { key: "electron_electron", name: "Electron–electron", slot: 3 },
  { key: "exchange_correlation", name: "Exchange–correlation", slot: 4 },
];

/** One part of an energy, drawn from `from` to `to`. */
export interface Segment extends Term {
  /** In kcal/mol; negative if it lowers the energy. */
  value: number;
  /** Start, in kcal/mol from zero. */
  from: number;
  to: number;
}

/** An energy stacked out from zero. */
export interface Stack {
  segments: Segment[];
  /** Sum of the parts, in kcal/mol. */
  net: number;
  /** Extent of the lowering parts below zero; zero if none. */
  low: number;
  /** Extent of the raising parts above zero. */
  high: number;
}

/**
 * Stacks raising terms rightward and lowering terms leftward from zero, in {@link TERMS} order, since the terms are large and
 * nearly cancel and a stack starting at the first would hide that.
 *
 * @param terms in hartree
 * @returns the stack, in kcal/mol
 */
export function stack(terms: EnergyTerms): Stack {
  let low = 0;
  let high = 0;
  let net = 0;
  const segments = TERMS.map((term) => {
    const value = toKcal(terms[term.key]);
    net += value;
    if (value >= 0) {
      const segment = { ...term, value, from: high, to: high + value };
      high = segment.to;
      return segment;
    }
    const segment = { ...term, value, from: low, to: low + value };
    low = segment.to;
    return segment;
  });
  return { segments, net, low, high };
}
