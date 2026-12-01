import {MathUtils, Object3D, Quaternion, Vector3} from "three";
import {TransformControls} from "three/examples/jsm/controls/TransformControls.js";
import type {Stage} from "../../../render/stage";
import type {CameraLock} from "../camera/CameraLock";

/** What the handle changes: a bond's length by sliding, its torsion by turning about it, or the angle between two bonds by turning about their shared atom. */
export type MeasurementMode = "length" | "turn" | "angle";

/** Limits on a dragged bond length's size, in angstroms, matching what the session accepts. */
export const MIN_DRAGGED_LENGTH = 0.1;
export const MAX_DRAGGED_LENGTH = 10;

/** What a measurement handle reports back. */
export interface MeasurementHooks {
  /** The handle has put the bond at `value`; `done` is true for the last report. */
  change(value: number, done: boolean): void;
  /** The drag was abandoned. */
  cancel(): void;
}

/**
 * The bond length after a handle has slid along it, signed along the bond as it was at grab time.
 *
 * Sliding past zero goes negative, putting the atoms on opposite sides; the value jumps across the gap between the shortest lengths.
 *
 * @param start the length at grab time, in angstroms
 * @param slid the handle's movement from the first atom towards the second, in angstroms
 * @param sign 1 if the handle is on the second atom, -1 if on the first
 * @returns the signed length, its size clamped to the accepted limits
 */
export function draggedLength(start: number, slid: number, sign: 1 | -1): number {
  const length = start + sign * slid;
  const size = MathUtils.clamp(Math.abs(length), MIN_DRAGGED_LENGTH, MAX_DRAGGED_LENGTH);
  return length < 0 ? -size : size;
}

/**
 * The torsion after a handle has turned about the bond.
 *
 * @param start the torsion at grab time, in degrees
 * @param turn the rotation since, about the bond's axis from the first atom towards the second
 * @returns the start plus the turn, in degrees, not wrapped
 */
export function draggedTorsion(start: number, turn: Quaternion): number {
  // a turn about one axis is (sin(a/2) along it, cos(a/2)), so atan2 recovers the signed angle
  return start + MathUtils.radToDeg(2 * Math.atan2(turn.x, turn.w));
}

/**
 * The bond angle after a handle has turned about its axis.
 *
 * Not wrapped into half a circle: past a straight line the arm goes round to the other side of the plane, and the session treats angles a whole turn apart as the same.
 *
 * @param start the angle at grab time, in degrees
 * @param turn the rotation since, about the axis that opens the angle
 * @returns the angle in degrees
 */
export function draggedAngle(start: number, turn: Quaternion): number {
  return draggedTorsion(start, turn);
}

/** A handle on a bond or atom: an arrow that slides to change a length, or a ring that turns to change a torsion or angle. */
export class MeasurementHandles {
  private readonly controls: TransformControls;
  /** Stands where the handle is, x axis along the bond; the controls move it and this reads it. */
  private readonly proxy = new Object3D();
  private mode: MeasurementMode | null = null;

  /** Unit vector along the bond in the scene, from its first atom to its second. */
  private axis = new Vector3(1, 0, 0);

  /** 1 if the handle sits on the atom that moves with it, -1 if on the other. */
  private sign: 1 | -1 = 1;

  /** The length (angstroms) or torsion/angle (degrees) now, which a drag is measured from. */

  private value = 0;

  /** The handle's pose and the measured value at grab time; null while not held. */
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
   * Shows the handle, or moves it to where the bond now is; does nothing while held.
   *
   * @param at where it sits, in the scene
   * @param axis the unit vector along the bond, first atom to second, in the scene
   * @param value the length in angstroms or the torsion/angle in degrees a drag is measured from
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

  /** Takes the handle away, abandoning a drag in progress. */
  hide(): void {
    if (this.start) {
      this.cancel();
    }
    this.mode = null;
    this.controls.detach();
    this.stage.requestRender();
  }

  /** Abandons the drag in progress; the owner puts the bond back. */
  cancel(): void {
    const start = this.start;
    if (!start) {
      return;
    }
    this.start = null;

    this.proxy.position.copy(start.position);
    this.proxy.quaternion.copy(start.rotation);

    // the controls think the handle is held until the button comes up, so detach and reattach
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

  /** Tells the hooks where the handle has got to; `done` is true when it was just let go. */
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
