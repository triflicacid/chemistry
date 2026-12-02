/** What the carry rule needs of an atom. */
export interface CarrySite {
  id: string;
  element: string;
  /** The atoms it is bonded to. */
  neighbours: readonly string[];
}

/** Adds the terminal hydrogens that travel with the given atoms, once each, after the originals. */
export function withTerminalHydrogens(ids: Iterable<string>, site: (id: string) => CarrySite | undefined): string[] {
  const moving = new Set(ids);

  for (const id of [...moving]) {
    const atom = site(id);
    if (!atom || atom.element === "H") {
      continue;
    }

    for (const neighbour of atom.neighbours) {
      const other = site(neighbour);
      if (other && other.element === "H" && other.neighbours.length === 1) {
        moving.add(other.id);
      }
    }
  }

  return [...moving];
}
