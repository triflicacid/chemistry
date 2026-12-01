import {Group, MeshStandardMaterial, Vector3} from "three";
import {disposeMaterials} from "../../../render/dispose";
import type {Primitives} from "../../../render/primitives";
import type {Stage} from "../../../render/stage";
import {
    arrowLength,
    ATOM_ARROW,
    KCAL_PER_HARTREE,
    largest,
    magnitude,
    NET_ARROW,
    toKcalPerAngstrom,
    TORQUE_ARROW
} from "../../layout/forceArrows";
import type {ForcesResult} from "../../session/messages";
import type {MoleculeScene} from "./MoleculeScene";

export const ATOM_COLOUR = "#0f9d8a";

export const NET_COLOUR = "#e8590c";

export const TORQUE_COLOUR = "#9c36b6";

/** How the arrows are drawn. */
export interface ForceOptions {
  /** Multiplier on the usual arrow length. */
  scale: number;
  /** Whether to also draw each molecule's total force and torque. */
  net: boolean;
  /** Whether to label each arrow with its size and mark atoms whose force is too small to draw. */
  debug: boolean;
}

/** Arrows for the force on each atom from the other molecules, and optionally each molecule's total force and torque. */
export class ForceArrows {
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

  /** Redraws the arrows; the result must be for the structure now drawn, and null draws none. */
  show(result: ForcesResult | null, options: ForceOptions): void {
    const { content, atomById } = this.scene;
    if (this.marks) {
      content.remove(this.marks);
      disposeMaterials(this.marks);
      this.marks = null;
    }

    if (result && result.status === "complete") {
      const marks = new Group();
      const biggest = largest(result);
      const arrow = (from: Vector3, direction: Vector3, length: number, radius: number, colour: string, note: string) => {
        if (length > 0) {
          const material = new MeshStandardMaterial({ color: colour, roughness: 0.5 });
          const tip = from.clone().addScaledVector(direction.normalize(), length);
          marks.add(this.kit.arrow(from, tip, radius, material));
          if (options.debug) {
            // beyond the tip so the label does not sit on the arrow
            const label = this.kit.labels.label(note, "#222222", 0.22);
            label.position.copy(tip).addScaledVector(direction, 0.25);
            marks.add(label);
          }
        }
      };

      for (const { id, force } of result.atoms) {
        const node = atomById.get(id);
        const length = arrowLength(magnitude(force), biggest.atom, ATOM_ARROW, options.scale);
        if (node && length > 0) {
          const direction = new Vector3(force.x, force.y, force.z).normalize();
          // start at the atom's surface so the arrow is not hidden inside it
          const start = node.at.clone().addScaledVector(direction, this.scene.radiusOf(node));
          arrow(start, direction, length, 0.04, ATOM_COLOUR, `${toKcalPerAngstrom(magnitude(force)).toFixed(2)} kcal/mol/�`);
        } else if (node && options.debug) {
          // too small to draw; debug mode still shows its value
          const label = this.kit.labels.label(`${toKcalPerAngstrom(magnitude(force)).toFixed(3)}`, "#6e6e6e", 0.18);
          label.position.copy(node.at).setY(node.at.y + this.scene.radiusOf(node) + 0.2);
          marks.add(label);
        }
      }

      if (options.net) {
        for (const { centre, force, torque } of result.fragments) {
          const middle = new Vector3(centre.x, centre.y, centre.z);
          const total = `total ${toKcalPerAngstrom(magnitude(force)).toFixed(2)} kcal/mol/�`;
          const turn = `torque ${(magnitude(torque) * KCAL_PER_HARTREE).toFixed(2)} kcal/mol`;
          arrow(middle, new Vector3(force.x, force.y, force.z), arrowLength(magnitude(force), biggest.net, NET_ARROW, options.scale), 0.07, NET_COLOUR, total);
          arrow(middle, new Vector3(torque.x, torque.y, torque.z), arrowLength(magnitude(torque), biggest.torque, TORQUE_ARROW, options.scale), 0.06, TORQUE_COLOUR, turn);
        }
      }

      content.add(marks);
      this.marks = marks;
    }
    this.stage.requestRender();
  }
}
