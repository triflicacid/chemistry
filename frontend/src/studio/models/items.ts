/** A molecule is one disconnected part of the graph; a ring is a named set of atoms and bonds that is not drawn on its own. */
export type ItemKind = "atom" | "bond" | "molecule" | "ring";

/** Something that can be selected or hovered. */
export interface Item {
  readonly kind: ItemKind;
  /** An atom or bond identifier, the key of a fragment for a molecule, or a ring identifier. */
  readonly id: string;
}

/** The kinds that can be picked directly in the viewport. */
export type PartKind = "atom" | "bond";

/** An atom or bond. */
export interface PartItem extends Item {
  readonly kind: PartKind;
}

/** A set of atoms and bonds, by identifier. */
export interface ItemSet {
  readonly atoms: ReadonlySet<string>;
  readonly bonds: ReadonlySet<string>;
}

export const NO_ITEMS: ItemSet = { atoms: new Set(), bonds: new Set() };

/** What to tint on the molecule, strongest last. */
export interface Emphasis {
  selected: ItemSet;
  active: ItemSet;
  hover: ItemSet;
  /** Atoms tinted in their own colour; `colour` indexes END_COLOURS. */
  ends?: readonly { id: string; colour: number }[];
  /** The side of a bond that a turn leaves in place. */
  held?: ItemSet;
  /** The marked atom the held side stays fixed at. */
  anchor?: string;
}

/** Whether a selection covers every molecule of the session. */
export function selectsEveryMolecule(items: readonly Item[], molecules: number): boolean {
  return new Set(items.filter((item) => item.kind === "molecule").map((item) => item.id)).size >= Math.max(1, molecules);
}

/** Names an item as a string that is equal for equal items. */
export function keyOf(item: Item): string {
  return `${item.kind}:${item.id}`;
}

/** Whether two items are the same; two nulls are. */
export function sameItem(a: Item | null, b: Item | null): boolean {
  return a === b || (a !== null && b !== null && a.kind === b.kind && a.id === b.id);
}
