import type {AtomMove, AtomPlacement, BondEdit, Pose} from "../session/messages";
import type {CameraState} from "../models/CameraModel";
import type {PartItem} from "../models/items";
import type {Constraint} from "./handles/dragPlane";

/** A pointer position in pixels. */
export interface ScreenPoint {
  x: number;
  y: number;
}

/** A rectangle on the screen, in pixels from the canvas's top left corner. */
export interface ScreenRect {
  x: number;
  y: number;
  width: number;
  height: number;
}

export interface StudioViewListener {
  /** The pointer moved over `pick`, or over nothing if null; not called while a button is held. */
  hover?(pick: PartItem | null, at: ScreenPoint): void;
  /** A left click that was not a camera drag; `additive` is true when shift, control or command was held. */
  click?(pick: PartItem | null, additive: boolean): void;
  /** Requests an atom at `placement`; resolves to its id, or null if none was placed. */
  place?(placement: AtomPlacement): Promise<string | null>;
  /** Requests a bond between two atoms, at the tool's current order. */
  bond?(first: string, second: string): Promise<void>;
  /** The edit tool's ring was resized by the scroll wheel. */
  ringSize?(size: number): void;
  /** The selection rectangle is at `rect`, or gone if null. */
  updateSelectionArea?(rect: ScreenRect | null): void;
  /** The selection rectangle was released over `atoms`. */
  releaseSelectionArea?(atoms: string[]): void;
  /** A drag of atom `id` began, carrying the rest of the selection if it is in it. */
  dragStart?(id: string): void;
  /** The dragged atoms are at `moves`; `done` is true for the last report, on release. */
  drag?(moves: AtomMove[], done: boolean): void;
  /** A drag was abandoned; `moves` restore the atoms' starting positions. */
  dragCancel?(moves: AtomMove[]): void;
  /** The move tool holds the drag to `constraint`, from a translating handle or its key. */
  constraint?(constraint: Constraint): void;
  /** Whether moving atoms carry their hydrogens, toggled by the move tool's key. */
  carryHydrogens?(carry: boolean): void;
  /** A molecule handle was grabbed while the molecule was at `from`. */
  moleculeDragStart?(from: Pose): void;
  /** The molecule is at `pose`; `done` is true for the last report, on release. */
  moleculeDrag?(pose: Pose, done: boolean): void;
  /** A molecule drag was abandoned and it returned to `from`. */
  moleculeDragCancel?(from: Pose): void;
  /** The bond is at `edit`; `done` is true for the last report, on release. */
  bondDrag?(edit: BondEdit, done: boolean): void;
  /** A bond drag was abandoned; the bond is to be restored. */
  bondDragCancel?(): void;
  /** The camera changed; `byUser` is false for the initial load from the server. */
  camera?(camera: CameraState, byUser: boolean): void;
}
