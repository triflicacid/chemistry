import {Group, Vector3} from "three";
import {disposeMaterials} from "../../../render/dispose";
import type {Primitives} from "../../../render/primitives";
import type {Stage} from "../../../render/stage";
import type {NumberedMolecule} from "../../models/MoleculeNumbersModel";
import type {MoleculeScene} from "./MoleculeScene";

const NUMBER_COLOUR = "#0b5fcc";

/** Label height in angstroms. */
const HEIGHT = 0.6;

/** Numeric labels at the centre of each molecule, kept in the molecule's group so they move with it. */
export class MoleculeNumbers {
  /** The numbers, or null while there are none. */
  private marks: Group | null = null;

  constructor(
    private readonly stage: Stage,
    private readonly kit: Primitives,
    private readonly scene: MoleculeScene,
  ) {}

  /** Drops the reference once the molecule's group has been cleared. */
  forget(): void {
    this.marks = null;
  }

  /** Redraws the numbers from the current atom positions; the molecules' atoms must belong to the structure now shown. */
  show(molecules: readonly NumberedMolecule[]): void {
    const { content, atomById } = this.scene;
    if (this.marks) {
      content.remove(this.marks);
      disposeMaterials(this.marks);
      this.marks = null;
    }

    if (molecules.length > 0) {
      const marks = new Group();
      for (const molecule of molecules) {
        const nodes = molecule.atoms.map((id) => atomById.get(id)).filter((node) => node !== undefined);
        if (nodes.length === 0) {
          continue;
        }
        const middle = nodes.reduce((sum, node) => sum.add(node.at), new Vector3()).divideScalar(nodes.length);
        const label = this.kit.labels.label(molecule.text, NUMBER_COLOUR, HEIGHT);
        label.position.copy(middle);
        marks.add(label);
      }
      content.add(marks);
      this.marks = marks;
    }
    this.stage.requestRender();
  }
}
