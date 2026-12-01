import {type Group, Object3D, Quaternion, Vector3} from "three";
import {TransformControls} from "three/examples/jsm/controls/TransformControls.js";
import type {Pose} from "../../session/messages";
import type {Stage} from "../../../render/stage";
import type {CameraLock} from "../camera/CameraLock";
import type {Space} from "../../models/ToolModel";
import {type Constraint, constraintOfHandle} from "./dragPlane";

/** What a molecule handle does: carry the molecule, turn it, or carry the selected atoms, which changes their coordinates and not the pose. */
export type MoleculeHandleMode = "translate" | "rotate" | "atoms";

/** What molecule handles report back. */
export interface MoleculeHandleHooks {
  /** A handle was grabbed; `held` is what it holds a move to, null for a rotate handle. */
  grab(held: Constraint | null): void;
  /** A handle was grabbed with the molecule at `from`. */
  start(from: Pose): void;
  /** The handle put the molecule at `pose`; `done` is true for the last report. */
  change(pose: Pose, done: boolean): void;
  /** The drag was abandoned and the molecule put back at `from`. */
  cancel(from: Pose): void;
  /** A handle was grabbed in the atoms mode. */
  shiftStart(): void;
  /** The handle carried the atoms `offset` from pick-up, in the molecule's own frame; `done` is true for the last report. */
  shift(offset: Vector3, done: boolean): void;
  /** A drag in the atoms mode was abandoned. */
  shiftCancel(): void;
  /** Lets the owner adjust where a translate handle puts the pivot; null leaves it. */
  snap(pivot: Vector3, held: Constraint, inverted: boolean): Vector3 | null;
  /** A drag ended, by release or abandonment, so any snap indicator can go. */
  snapEnd(): void;
}

/** The handles for moving or turning a whole molecule. */
export class MoleculeHandles {
  private readonly controls: TransformControls;
  /** Stands at the pivot; the controls move it and this reads it. */
  private readonly proxy = new Object3D();
  private mode: MoleculeHandleMode | null = null;

  /** The molecule's and proxy's poses at grab time; null while not held. */
  private start: { position: Vector3; rotation: Quaternion; pivot: Vector3; handleRotation: Quaternion } | null = null;
  /** Whether Ctrl or Cmd was held at the pointer's last event. */
  private inverted = false;
  private readonly onPointer = (event: PointerEvent): void => {
    this.inverted = event.ctrlKey || event.metaKey;
  };

  constructor(
    private readonly stage: Stage,
    private readonly molecule: Group,
    private readonly lock: CameraLock,
    private readonly hooks: MoleculeHandleHooks,
  ) {
    this.controls = new TransformControls(stage.camera, stage.canvas);
    this.controls.size = 0.9;

    stage.scene.add(this.proxy, this.controls.getHelper());

    this.controls.addEventListener("change", () => stage.requestRender());
    this.controls.addEventListener("dragging-changed", (event) => {
      if (event.value) {
        lock.hold("moleculeHandles");
      } else {
        lock.release("moleculeHandles");
      }
    });
    this.controls.addEventListener("mouseDown", () => {
      if (this.controls.axis !== null) {
        this.hooks.grab(constraintOfHandle(this.controls.axis));
      }
      this.start = {
        position: this.molecule.position.clone(),
        rotation: this.molecule.quaternion.clone(),
        pivot: this.proxy.position.clone(),
        handleRotation: this.proxy.quaternion.clone(),
      };
      if (this.mode === "atoms") {
        this.hooks.shiftStart();
      } else {
        this.hooks.start(this.poseOf(this.start.position, this.start.rotation));
      }
    });
    this.controls.addEventListener("objectChange", () => {
      this.snap();
      if (this.follow()) {
        this.report(false);
      }
    });
    this.controls.addEventListener("mouseUp", () => {
      this.hooks.snapEnd();
      if (this.follow()) {
        this.report(true);
        this.start = null;
      }
    });
    // capture phase, so the state is current before the controls handle the same event
    window.addEventListener("pointerdown", this.onPointer, true);
    window.addEventListener("pointermove", this.onPointer, true);
    window.addEventListener("pointerup", this.onPointer, true);
  }

  /** Whether the pointer is over a handle. */
  get hovered(): boolean {
    return this.mode !== null && this.controls.axis !== null;
  }

  /** Where the handles are in the scene, following a drag; null while hidden. */
  get position(): Vector3 | null {
    return this.mode === null ? null : this.proxy.position.clone();
  }

  /** Whether a handle is held. */
  get dragging(): boolean {
    return this.start !== null;
  }

  /**
   * Shows the handles for a mode, or moves them to a new pivot; does nothing while a handle is held.
   *
   * @param space whether the handles follow the scene's axes or the molecule's
   * @param pivot where in the scene the handles sit and the molecule turns about
   * @param axis for the rotate mode, the scene direction of the one line to turn about; null offers every axis
   */
  show(mode: MoleculeHandleMode, space: Space, pivot: Vector3, axis: Vector3 | null = null): void {
    if (this.start) {
      return;
    }

    const about = mode === "rotate" ? axis : null;
    this.mode = mode;
    this.proxy.position.copy(pivot);
    if (about) {
      this.proxy.quaternion.setFromUnitVectors(new Vector3(1, 0, 0), about);
    } else {
      this.proxy.quaternion.copy(this.molecule.quaternion);
    }
    this.controls.setMode(mode === "atoms" ? "translate" : mode);
    // about a bond the handles follow it: x turns about the bond itself, the others about what is across it
    this.controls.setSpace(about ? "local" : space);
    this.controls.showX = true;
    this.controls.showY = true;
    this.controls.showZ = true;
    this.controls.attach(this.proxy);
    this.stage.requestRender();
  }

  /** Takes the handles away, abandoning a drag in progress. */
  hide(): void {
    if (this.start) {
      this.cancel();
    }
    this.mode = null;
    this.controls.detach();
    this.stage.requestRender();
  }

  /** Abandons the drag in progress, putting the molecule back where it was picked up. */
  cancel(): void {
    const start = this.start;
    if (!start) {
      return;
    }
    this.start = null;
    this.hooks.snapEnd();

    if (this.mode !== "atoms") {
      this.molecule.position.copy(start.position);
      this.molecule.quaternion.copy(start.rotation);
      this.molecule.updateMatrixWorld(true);
    }
    this.proxy.position.copy(start.pivot);
    this.proxy.quaternion.copy(start.handleRotation);

    // the controls think a handle is held until the button comes up, so detach and reattach
    this.controls.detach();
    if (this.mode) {
      this.controls.attach(this.proxy);
    }
    this.stage.requestRender();
    if (this.mode === "atoms") {
      this.hooks.shiftCancel();
    } else {
      this.hooks.cancel(this.poseOf(start.position, start.rotation));
    }
  }

  /** Releases the handles. */
  dispose(): void {
    window.removeEventListener("pointerdown", this.onPointer, true);
    window.removeEventListener("pointermove", this.onPointer, true);
    window.removeEventListener("pointerup", this.onPointer, true);
    this.lock.release("moleculeHandles");
    this.stage.scene.remove(this.proxy, this.controls.getHelper());
    this.controls.dispose();
  }

  /** Moves the proxy to the grid point the hooks offer, for translate handles only. */
  private snap(): void {
    const held = constraintOfHandle(this.controls.axis);
    if (!this.start || this.mode === "rotate" || held === null) {
      return;
    }

    const snapped = this.hooks.snap(this.proxy.position, held, this.inverted);
    if (snapped) {
      this.proxy.position.copy(snapped);
      this.stage.requestRender();
    }
  }

  /** Tells the hooks where the handle has got to; `done` is true when it was just let go. */
  private report(done: boolean): void {
    const start = this.start;
    if (!start) {
      return;
    }

    if (this.mode === "atoms") {
      // the proxy is in scene space and atoms are placed in the molecule's own frame
      const offset = this.proxy.position.clone().sub(start.pivot).applyQuaternion(this.molecule.quaternion.clone().invert());
      this.hooks.shift(offset, done);
    } else {
      this.hooks.change(this.current(), done);
    }
  }

  /**
   * Turns the molecule as the proxy has turned, about the pivot the proxy began on; in the atoms mode the molecule stays put.
   *
   * @returns whether a handle is held, i.e. there is anything to follow
   */
  private follow(): boolean {
    const start = this.start;
    if (!start) {
      return false;
    }
    if (this.mode === "atoms") {
      return true;
    }

    const turn = this.proxy.quaternion.clone().multiply(start.handleRotation.clone().invert());
    this.molecule.quaternion.copy(turn).multiply(start.rotation);
    this.molecule.position.copy(start.position).sub(start.pivot).applyQuaternion(turn).add(this.proxy.position);
    this.molecule.updateMatrixWorld(true);
    this.stage.requestRender();
    return true;
  }

  private current(): Pose {
    return this.poseOf(this.molecule.position, this.molecule.quaternion);
  }

  private poseOf(position: Vector3, rotation: Quaternion): Pose {
    return { position: { x: position.x, y: position.y, z: position.z }, rotation: { x: rotation.x, y: rotation.y, z: rotation.z, w: rotation.w } };
  }
}
