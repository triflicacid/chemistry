import type {Vector3} from "three";
import {UP} from "./primitives";

/** The camera's `up` (unit vector) rolled by `angle` radians, counterclockwise positive, about `forward` (any length). */
export function rolled(up: Vector3, forward: Vector3, angle: number): Vector3 {
  return up.clone().applyAxisAngle(forward.clone().normalize(), angle).normalize();
}

/** The roll from level in radians, -π to π counterclockwise positive; 0 when looking along the scene's up. */
export function rollOf(up: Vector3, forward: Vector3): number {
  const along = forward.clone().normalize();
  const level = UP.clone().addScaledVector(along, -UP.dot(along));
  if (level.lengthSq() < 1e-12) {
    return 0;
  }
  level.normalize();
  return Math.atan2(along.dot(level.clone().cross(up)), level.dot(up));
}

/** The shortest step between two angles, in radians from -π up to π. */
export function sweep(from: number, to: number): number {
  const turn = 2 * Math.PI;
  return ((((to - from) % turn) + turn + Math.PI) % turn) - Math.PI;
}
