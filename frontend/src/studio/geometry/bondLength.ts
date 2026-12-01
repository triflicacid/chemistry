import type {StateIndex} from "./StateIndex";

/** Which atom of a bond stays where it is when the bond is made longer or shorter, or turned: its first, its second or neither. */
export type Hold = "first" | "second" | "both";

/**
 * Finds the atoms an edit of a bond would move; this previews an edit, and the session is the authority on what moves.
 *
 * @param turning whether the bond is to be turned, which a ring bond cannot be, rather than lengthened
 * @returns the atoms that would move, or null if the bond cannot be turned because it is in a ring
 */
export function movers(index: StateIndex, bond: { id: string; first: string; second: string }, hold: Hold, turning: boolean): Set<string> | null {
  const moved = new Set<string>();
  for (const [end, stays] of [[bond.first, "first"], [bond.second, "second"]] as const) {
    if (hold === stays) {
      continue;
    }
    const side = sideOf(index, bond, end);
    if (side === null && turning) {
      return null;
    }
    // a ring bond is lengthened by moving only its atoms
    (side ?? [end]).forEach((id) => moved.add(id));
  }
  return moved;
}

/**
 * Finds the side of a bond that turning it leaves where it is.
 *
 * @returns the atoms and bonds of the held side and the atom it is held at, or null if neither is held or the bond is in a ring
 */
export function heldSide(
  index: StateIndex,
  bond: { id: string; first: string; second: string },
  hold: Hold,
): { atoms: Set<string>; bonds: Set<string>; anchor: string } | null {
  if (hold === "both") {
    return null;
  }
  const anchor = hold === "first" ? bond.first : bond.second;
  const atoms = sideOf(index, bond, anchor);
  if (!atoms) {
    return null;
  }
  const bonds = new Set<string>();
  for (const id of atoms) {
    index.bondsOf(id).forEach((next) => atoms.has(next.first) && atoms.has(next.second) && bonds.add(next.id));
  }
  return { atoms, bonds, anchor };
}

/**
 * Finds the atoms on one side of a bond: those reachable from `start` without crossing it.
 *
 * @returns the atoms on that side, including `start`, or null for a bond in a ring, where the other end is reachable too
 */
export function sideOf(index: StateIndex, bond: { id: string; first: string; second: string }, start: string): Set<string> | null {
  const other = start === bond.first ? bond.second : bond.first;
  const side = new Set([start]);
  const pending = [start];

  while (pending.length > 0) {
    const here = pending.pop() as string;
    for (const next of index.bondsOf(here)) {
      if (next.id === bond.id) {
        continue;
      }
      const reached = next.first === here ? next.second : next.first;
      if (reached === other) {
        return null;
      }
      if (!side.has(reached)) {
        side.add(reached);
        pending.push(reached);
      }
    }
  }
  return side;
}
