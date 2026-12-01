import {Observable} from "./observable";

/** A molecule to write a number beside in the scene. */
export interface NumberedMolecule {
  /** The number is written at the middle of these atoms. */
  atoms: readonly string[];
  text: string;
}

/** The molecules to number in the scene. */
export class MoleculeNumbersModel extends Observable<readonly NumberedMolecule[]> {
  constructor() {
    super([]);
  }

  to(molecules: readonly NumberedMolecule[]): void {
    const held = this.get();
    const same = held.length === molecules.length && held.every((each, i) => each.text === molecules[i]?.text && each.atoms.join(",") === molecules[i]?.atoms.join(","));
    if (!same) {
      this.set(molecules);
    }
  }
}
