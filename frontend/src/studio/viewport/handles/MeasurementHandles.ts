import {MathUtils, Object3D, Quaternion, Vector3} from "three";
import {TransformControls} from "three/examples/jsm/controls/TransformControls.js";
import type {Stage} from "../../../render/stage";
import type {CameraLock} from "../camera/CameraLock";

/** What the handle changes: a bond's length, its torsion, or the angle between two bonds. */
export type MeasurementMode = "length" | "turn" | "angle";

/** Bounds on a dragged bond length in angstroms, matching what the session accepts. */
export const MIN_DRAGGED_LENGTH = 0.1;
export const MAX_DRAGGED_LENGTH = 10;

/** Callbacks for what a handle reports. */
export interface MeasurementHooks {
  /** The handle put the bond at `value`; `done` marks the last report. */
  change(value: number, done: boolean): void;
  /** The drag was abandoned. */
  cancel(): void;
}

/**
 * The signed bond length after sliding the handle, in angstroms, with its size clamped to the accepted limits.
 *
 * Sliding past zero goes negative (atoms on opposite sides), jumping the gap between the shortest lengths.
 *
 * @param start length at grab time
 * @param slid handle movement from the first atom towards the second
 * @param sign 1 if the handle is on the second atom, -1 if on the first
 */
export function draggedLength(start: number, slid: number, sign: 1 | -1): number {
  const length = start + sign * slid;
  const size = MathUtils.clamp(Math.abs(length), MIN_DRAGGED_LENGTH, MAX_DRAGGED_LENGTH);
  return length < 0 ? -size : size;
}

/** The torsion in degrees after turning about the bond from the first atom towards the second; not wrapped. */
export function draggedTorsion(start: number, turn: Quaternion): number {
  // a turn about one axis is (sin(a/2) along it, cos(a/2)), so atan2 recovers the signed angle
  return start + MathUtils.radToDeg(2 * Math.atan2(turn.x, turn.w));
}

/**
 * The bond angle in degrees after turning about the axis that opens it.
 *
 * Not wrapped: past a straight line the arm crosses the plane, and the session treats angles a whole turn apart as equal.
 */
export function draggedAngle(start: number, turn: Quaternion): number {
  return draggedTorsion(start, turn);
}

/** A bond or atom handle that slides to change a length or turns to change a torsion or angle. */
export class MeasurementHandles {
  private readonly controls: TransformControls;
  /** Stands where the handle is, x axis along the bond. */
  private readonly proxy = new Object3D();
  private mode: MeasurementMode | null = null;

  /** Unit vector along the bond in the scene, first atom to second. */
  private axis = new Vector3(1, 0, 0);

  /** 1 if the handle sits on the atom that moves with it, -1 if on the other. */
  private sign: 1 | -1 = 1;

  /** Length (angstroms) or torsion/angle (degrees) a drag is measured from. */
  private value = 0;

  /** Pose and value at grab time; null while not held. */
  private start: { position: Vector3; rotation: Quaternion; value: number } | null = null;

  constructor(
    private readonly stage: Stage,
    private readonly lock: CameraLock,
    private readonly hooks: MeasurementHooks,
  ) {
    this.controls = new TransformControls(stage.camera, stage.canvas);
    this.controls.size = 0.8;
    this.controls.setSpace("local");
    // only x, which is the bond's axis
    this.controls.showY = false;
    this.controls.showZ = false;

    stage.scene.add(this.proxy, this.controls.getHelper());

    this.controls.addEventListener("change", () => stage.requestRender());
    this.controls.addEventListener("dragging-changed", (event) => {
      if (event.value) {
        lock.hold("bondHandles");
      } else {
        lock.release("bondHandles");
      }
    });
    this.controls.addEventListener("mouseDown", () => {
      this.start = { position: this.proxy.position.clone(), rotation: this.proxy.quaternion.clone(), value: this.value };
    });
    this.controls.addEventListener("objectChange", () => this.report(false));
    this.controls.addEventListener("mouseUp", () => {
      if (this.start) {
        this.report(true);
        this.start = null;
      }
    });
  }

  /** Whether the pointer is over the handle. */
  get hovered(): boolean {
    return this.mode !== null && this.controls.axis !== null;
  }

  /** Whether the handle is held. */
  get dragging(): boolean {
    return this.start !== null;
  }

  /**
   * Shows or moves the handle; ignored while held.
   *
   * @param at scene position
   * @param axis unit vector along the bond in the scene, first atom to second
   * @param value length in angstroms or torsion/angle in degrees a drag is measured from
   * @param sign for a length handle, 1 if on the atom that moves with it, -1 if on the other
   */
  show(mode: MeasurementMode, at: Vector3, axis: Vector3, value: number, sign: 1 | -1): void {
    if (this.start) {
      return;
    }

    this.mode = mode;
    this.axis = axis.clone().normalize();
    this.sign = sign;
    this.value = value;
    this.proxy.position.copy(at);
    this.proxy.quaternion.setFromUnitVectors(new Vector3(1, 0, 0), this.axis);
    this.controls.setMode(mode === "length" ? "translate" : "rotate");
    this.controls.attach(this.proxy);
    this.stage.requestRender();
  }

  /** Hides the handle, abandoning any drag. */
  hide(): void {
    if (this.start) {
      this.cancel();
    }
    this.mode = null;
    this.controls.detach();
    this.stage.requestRender();
  }

  /** Abandons the drag; the owner restores the bond. */
  cancel(): void {
    const start = this.start;
    if (!start) {
      return;
    }
    this.start = null;

    this.proxy.position.copy(start.position);
    this.proxy.quaternion.copy(start.rotation);

    // the controls consider the handle held until release, so detach and reattach
    this.controls.detach();
    if (this.mode) {
      this.controls.attach(this.proxy);
    }
    this.stage.requestRender();
    this.hooks.cancel();
  }

  dispose(): void {
    this.lock.release("bondHandles");
    this.stage.scene.remove(this.proxy, this.controls.getHelper());
    this.controls.dispose();
  }

  /** Reports the value to the hooks; `done` marks release. */
  private report(done: boolean): void {
    const start = this.start;
    if (!start) {
      return;
    }

    if (this.mode === "length") {
      const slid = this.proxy.position.clone().sub(start.position).dot(this.axis);
      this.hooks.change(draggedLength(start.value, slid, this.sign), done);
    } else {
      const turn = start.rotation.clone().invert().multiply(this.proxy.quaternion);
      this.hooks.change(this.mode === "angle" ? draggedAngle(start.value, turn) : draggedTorsion(start.value, turn), done);
    }
  }
}
