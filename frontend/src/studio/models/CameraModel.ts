import type {Vec3} from "../../api/types/structure";
import {Observable} from "./observable";

/** The furthest the camera may look up or down, in degrees; straight up or down has no yaw. */
export const MAX_PITCH = 89;

/** The nearest the camera may be to the point it looks at, in ångströms. */
export const MIN_DISTANCE = 0.1;

/** The narrowest and widest the camera's vertical field of view may be, in degrees. */
export const MIN_FOV = 5;
export const MAX_FOV = 120;

/** The camera orbits a target: its position is the target plus a distance along the direction given by yaw and pitch. */
export interface CameraState {
  /** In ångströms. */
  position: Vec3;
  /** The point looked at and orbited, in ångströms. */
  target: Vec3;
  /** Rotation about the scene's up from the +z axis towards +x, in degrees. */
  yaw: number;
  /** Elevation above the level of the target, in degrees. */
  pitch: number;
  /** From the target, in ångströms. */
  distance: number;
  /** Vertical field of view, in degrees. */
  fov: number;
  /** Counterclockwise turn of the picture about the view direction, in degrees. */
  roll: number;
}

/** Any of these at once; a position wins over yaw, pitch or distance, and a lone target leaves the camera in place and turns it. */
export type CameraEdit = Partial<Pick<CameraState, "position" | "target" | "yaw" | "pitch" | "distance" | "fov" | "roll">>;

/** Derives yaw and pitch (degrees) and distance from a camera position and target; yaw and pitch are 0 when they coincide. */
export function orbitOf(position: Vec3, target: Vec3): Pick<CameraState, "yaw" | "pitch" | "distance"> {
  const x = position.x - target.x;
  const y = position.y - target.y;
  const z = position.z - target.z;
  const distance = Math.hypot(x, y, z);
  if (distance === 0) {
    return { yaw: 0, pitch: 0, distance };
  }
  return {
    yaw: (Math.atan2(x, z) * 180) / Math.PI,
    pitch: (Math.asin(Math.max(-1, Math.min(1, y / distance))) * 180) / Math.PI,
    distance,
  };
}

/** The inverse of {@link orbitOf}; yaw and pitch in degrees. */
export function positionAt(target: Vec3, yaw: number, pitch: number, distance: number): Vec3 {
  const around = (yaw * Math.PI) / 180;
  const above = (pitch * Math.PI) / 180;
  return {
    x: target.x + Math.cos(above) * Math.sin(around) * distance,
    y: target.y + Math.sin(above) * distance,
    z: target.z + Math.cos(above) * Math.cos(around) * distance,
  };
}

/**
 * Applies an edit to a camera.
 *
 * @returns the new position, target, fov and roll (roll normalised to -180..180), or null if the edit would put the camera
 *     on its target or contains non-finite numbers
 */
export function edited(camera: CameraState, edit: CameraEdit): Pick<CameraState, "position" | "target" | "fov" | "roll"> | null {
  const target = edit.target ?? camera.target;
  const fov = Math.max(MIN_FOV, Math.min(MAX_FOV, edit.fov ?? camera.fov));
  const position =
    edit.position ??
    (edit.yaw !== undefined || edit.pitch !== undefined || edit.distance !== undefined
      ? positionAt(
          target,
          edit.yaw ?? camera.yaw,
          Math.max(-MAX_PITCH, Math.min(MAX_PITCH, edit.pitch ?? camera.pitch)),
          edit.distance ?? camera.distance,
        )
      : camera.position);

  const turned = edit.roll ?? camera.roll;
  const roll = turned - 360 * Math.round(turned / 360);

  const numbers = [fov, roll, target.x, target.y, target.z, position.x, position.y, position.z];
  if (!numbers.every(Number.isFinite) || orbitOf(position, target).distance < MIN_DISTANCE) {
    return null;
  }
  return { position, target, fov, roll };
}

/** The camera as the Inspector shows it; null until a viewport reports. */
export class CameraModel extends Observable<CameraState | null> {
  private handler: ((edit: CameraEdit) => void) | null = null;

  constructor() {
    super(null);
  }

  report(camera: CameraState): void {
    this.set(camera);
  }

  /** Registers the camera mover; returns the function that unregisters it. */
  handle(handler: (edit: CameraEdit) => void): () => void {
    this.handler = handler;
    return () => {
      if (this.handler === handler) {
        this.handler = null;
      }
    };
  }

  /** Does nothing if no viewport is handling edits. */
  edit(edit: CameraEdit): void {
    this.handler?.(edit);
  }
}
