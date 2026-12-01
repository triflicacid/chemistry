import type {Vector3} from "three";
import {UP} from "./primitives";

/**
 * The camera's up direction rolled about the direction it looks in; a positive angle turns the picture counterclockwise.
 *
 * @param up the camera's own up in the scene, as a unit vector; it differs from the scene's when looking along it
 * @param forward the direction the camera looks in, not necessarily unit length
 * @param angle in radians
 * @returns a unit vector
 */
export function rolled(up: Vector3, forward: Vector3, angle: number): Vector3 {
  return up.clone().applyAxisAngle(forward.clone().normalize(), angle).normalize();
}

/**
 * How far a camera is rolled from the level up (the scene's up as near as it can be while across the view direction),
 * the angle {@link rolled} turns a level camera's up by.
 *
 * @param up the camera's own up in the scene, as a unit vector
 * @param forward the direction the camera looks in, not necessarily unit length
 * @returns radians from -π to π, counterclockwise positive; 0 when looking along the scene's up, which has no level
 */
export function rollOf(up: Vector3, forward: Vector3): number {
  const along = forward.clone().normalize();
  const level = UP.clone().addScaledVector(along, -UP.dot(along));
  if (level.lengthSq() < 1e-12) {
    return 0;
  }
  level.normalize();
  return Math.atan2(along.dot(level.clone().cross(up)), level.dot(up));
}

/**
 * The shortest step from one angle to another, so crossing the wrap point is a small step.
 *
 * @param from radians
 * @param to radians
 * @returns radians from -π up to π, counterclockwise positive
 */
export function sweep(from: number, to: number): number {
  const turn = 2 * Math.PI;
  return ((((to - from) % turn) + turn + Math.PI) % turn) - Math.PI;
}
