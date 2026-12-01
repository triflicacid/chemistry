import type { FormulaInfo } from "./formula";

/** A range of characters, [start, end). */
export interface Span {
  start: number;
  end: number;
}

export interface AtomInfo {
  /** The atom's index in the molecule (data-atom). */
  index: number;
  element: string;
  atomic_number: number | null;
  isotope: number | null;
  charge: number;
  hydrogens: number;
  valence: number;
  aromatic: boolean;
  /** Indices into MoleculeMetadata.rings. */
  rings: number[];
  fragment: number;
  /** Where the atom is written in MoleculeMetadata.smiles. */
  span: Span | null;
  /** Where the atom is written in MoleculeMetadata.canonical_smiles. */
  canonical_span: Span | null;
}

export interface BondInfo {
  /** The bond's index in the molecule, (data-bond). */
  index: number;
  /** Atom indices. */
  first: number;
  second: number;
  order: string;
  rings: number[];
  spans: Span[];
  /** The same, in MoleculeMetadata.canonical_smiles. */
  canonical_spans: Span[];
}

export interface RingInfo {
  index: number;
  size: number;
  /** How the ring's bonds are written, which is independent of whether the ring is aromatic. */
  notation: "aromatic" | "mixed" | "plain";
  /** Index into MoleculeMetadata.systems, or null if the ring's atoms cannot all join one pi system. */
  system: number | null;
  /** Atom indices. */
  atoms: number[];
  bonds: number[];
  smiles: string;
  formula: string;
  /** Where each of atoms is written in smiles, in the same order. */
  spans: Span[];
}

/**
 * One conjugated pi system: a ring, or rings fused into a single plane.
 * It is aromatic when its bonds can be assigned alternating single and double bonds (`kekulisable`),
 * not by electron count: Huckel's 4n+2 governs a lone ring only (pyrene has 16 pi electrons).
 */
export interface SystemInfo {
  index: number;
  aromaticity: "aromatic" | "antiaromatic" | "nonaromatic";
  /** Whether the system's bonds can be assigned at all; false means it is not a readable structure. */
  kekulisable: boolean;
  /** The pi electrons counted over its atoms. */
  pi_electrons: number;
  /** How many of MoleculeMetadata.rings fused into it. */
  ring_count: number;
  /** Atom indices. */
  atoms: number[];
  bonds: number[];
  /** Indices into MoleculeMetadata.rings. */
  rings: number[];
}

export interface FragmentInfo {
  index: number;
  atoms: number[];
  bonds: number[];
  smiles: string;
  formula: string;
  charge: number;
}

export interface MoleculeMetadata {
  smiles: string;
  canonical_smiles: string;
  formula: FormulaInfo;
  atoms: AtomInfo[];
  bonds: BondInfo[];
  rings: RingInfo[];
  systems: SystemInfo[];
  fragments: FragmentInfo[];
}
