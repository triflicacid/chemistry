import type {Vec3} from "../../../../api/types/structure";
import type {Stage} from "../../../../render/stage";
import type {Binding} from "../../../keys/binding";
import type {Hold} from "../../../geometry/bondLength";
import type {AtomPlacement, BondOrder} from "../../../session/messages";
import type {Item} from "../../../models/items";
import type {StateIndex} from "../../../geometry/StateIndex";
import type {AngleView, EditClick, RotateTarget, Space, Tool, TorsionView} from "../../../models/ToolModel";
import type {CameraRig} from "../../camera/CameraRig";
import type {CameraLock} from "../../camera/CameraLock";
import type {Constraint} from "../../handles/dragPlane";
import type {BondHandleController} from "../../handles/BondHandleController";
import type {MoleculeHandleController} from "../../handles/MoleculeHandleController";
import type {CameraHud} from "../../hud/CameraHud";
import type {Annotations} from "../../scene/Annotations";
import type {MoleculeScene} from "../../scene/MoleculeScene";
import type {PanGuide} from "../../scene/PanGuide";
import type {ReferenceLayer} from "../../scene/ReferenceLayer";
import type {RingGuide} from "../../scene/RingGuide";
import type {StudioViewListener} from "../../StudioViewListener";
import type {InteractionHandler} from "../PointerRouter";

/** Settings and selection a mode is configured with. */
export interface ModeOptions {
  /** What a dragged atom is held to. */
  constraint: Constraint;
  /** Whether moving an atom carries the hydrogens bonded to it. */
  carryHydrogens: boolean;
  /** Whether a dragged atom snaps to the grid, while one is shown. */
  snap: boolean;
  /** Whether the rotate tool turns the whole molecule or what is inside it. */
  rotateTarget: RotateTarget;
  /** What a click does with the edit tool. */
  editClick: EditClick;
  /** How many atoms the edit tool's ring has. */
  ringSize: number;
  /** The order of the bonds the edit tool makes. */
  bondOrder: BondOrder;
  /** What is selected. */
  selection: readonly Item[];
  /** What the session's structure holds; null before it is known. */
  index: StateIndex | null;
  /** Which atom a bond or angle handle keeps in place. */
  hold: Hold;
  /** The torsion the Inspector shows, whose atoms the turn handle measures from. */
  torsion: TorsionView | null;
  /** The angle the Inspector shows, whose bonds the angle handle opens and closes. */
  angle: AngleView | null;
}

/** What a tool's mode uses of the view around it. */
export interface ModeHost {
  readonly stage: Stage;
  readonly scene: MoleculeScene;
  readonly rig: CameraRig;
  /** Keeps the camera's own controls off while something is held. */
  readonly lock: CameraLock;
  readonly reference: ReferenceLayer;
  readonly annotations: Annotations;
  readonly cameraHud: CameraHud;
  /** Debug overlay shown while the view is panned. */
  readonly panGuide: PanGuide;
  /** The handles on the molecule as a whole. */
  readonly molecule: MoleculeHandleController;
  /** The handle on a bond or an angle. */
  readonly bonds: BondHandleController;
  /** Whether constraints and the molecule's handles follow the scene's axes or the molecule's. */
  space(): Space;
  /** Moves atoms, redrawing them and what is drawn about them. */
  moveAtoms(moves: Iterable<readonly [string, Vec3]>): void;
  /** Draws the selection and hover as plain tints, without lengths or names. */
  setPlain(plain: boolean): void;
  /** Labels the lengths and names of what is selected or hovered; the tints are unchanged. */
  setMeasured(measured: boolean): void;
  /** Tells every listener something. */
  emit(tell: (listener: StudioViewListener) => void): void;
  /** Adds an atom; resolves to its name, or null if none was made. */
  place(placement: AtomPlacement): Promise<string | null>;
  /** Bonds two atoms. */
  join(first: string, second: string): Promise<void>;
  /** The ring the edit tool draws, which grows an atom into a ring. */
  readonly ringGuide: RingGuide;
}

/** How the viewport answers the pointer and keyboard while one {@link Tool} is chosen. */
export interface ToolMode extends InteractionHandler {
  readonly tool: Tool;
  /** Takes up the mode: sets its cursor and camera button mapping. */
  enter(): void;
  /** Puts the mode down, abandoning anything in hand and removing its handles. */
  exit(): void;
  /** Takes the tool's settings and the selection, and shows the handles they call for. */
  configure(options: ModeOptions): void;
  /** The drawn molecule was replaced, so nothing held of the old one remains valid. */
  reset(): void;
  /** The shortcuts the mode adds while in use. */
  keys(): Binding[];
  /** Whether the pointer is carrying an atom. */
  readonly dragging: boolean;
  /** The atoms being carried, at the positions the mode put them rather than the session's last. */
  held(): string[];
  /** Abandons a drag in progress, putting the atoms back where they were picked up. */
  cancelDrag(): void;
  /** Puts away what the mode shows that is not a drag; returns whether anything was dismissed. */
  dismiss?(): boolean;
  /** The cursor over the viewport when nothing is under the pointer. */
  resting(): string;
}
