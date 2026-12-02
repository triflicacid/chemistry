import {type Ray, Vector3} from "three";

/** What a dragged atom is held to: anywhere in the view plane, one axis, or one plane. */
export type Constraint = "free" | "x" | "y" | "z" | "xy" | "yz" | "xz";

/** The constraint each three.js translate handle holds, by handle name. */
const CONSTRAINT_OF_HANDLE: Readonly<Record<string, Constraint>> = {
  X: "x",
  Y: "y",
  Z: "z",
  XY: "xy",
  YZ: "yz",
  XZ: "xz",
  XYZ: "free",
};

/** The constraint a handle name such as `X`, `XZ` or `XYZ` holds; null for none or a rotate handle. */
export function constraintOfHandle(handle: string | null): Constraint | null {
  return (handle && CONSTRAINT_OF_HANDLE[handle]) || null;
}

/** Below this |ray·normal| a ray counts as parallel. */
const PARALLEL = 1e-6;

/** The direction of each axis, in the frame the drag is measured in. */
export interface Basis {
  x: Vector3;
  y: Vector3;
  z: Vector3;
}

/** The scene's own axes. */
export const STANDARD_BASIS: Basis = {
  x: new Vector3(1, 0, 0),
  y: new Vector3(0, 1, 0),
  z: new Vector3(0, 0, 1),
};

/**
 * Where a pointer ray meets the constraint.
 *
 * @param anchor a point the constraint passes through
 * @param viewDirection the way the camera looks
 * @param basis axis directions; everything must be in the same frame
 * @returns the point; null if the ray runs parallel or the plane is behind the pointer
 */
export function pointOnConstraint(
  ray: Ray,
  anchor: Vector3,
  constraint: Constraint,
  viewDirection: Vector3,
  basis: Basis = STANDARD_BASIS,
): Vector3 | null {
  if (constraint === "x" || constraint === "y" || constraint === "z") {
    return nearestOnAxis(ray, anchor, basis[constraint]);
  }

  const normal = constraint === "free" ? viewDirection : basis[constraint === "xy" ? "z" : constraint === "yz" ? "x" : "y"];
  const along = ray.direction.dot(normal);
  if (Math.abs(along) < PARALLEL) {
    return null;
  }

  const distance = anchor.clone().sub(ray.origin).dot(normal) / along;
  return distance < 0 ? null : ray.at(distance, new Vector3());
}

/**
 * Where an atom is after a drag; it keeps its offset from the pointer so it does not jump.
 *
 * @param before where the ray met the constraint at the start
 * @param start where the atom was at the start
 */
export function dragged(before: Vector3, now: Vector3, start: Vector3): Vector3 {
  return start.clone().add(now).sub(before);
}

/**
 * The constraint a key asks for: a letter holds to that axis, shift to the plane across it.
 *
 * @returns null if the key asks for none
 */
export function constraintForKey(current: Constraint, key: string, shift: boolean): Constraint | null {
  const axis = key.toLowerCase();
  if (axis !== "x" && axis !== "y" && axis !== "z") {
    return null;
  }

  const asked: Constraint = shift ? (axis === "x" ? "yz" : axis === "y" ? "xz" : "xy") : axis;
  return asked === current ? "free" : asked;
}

function nearestOnAxis(ray: Ray, anchor: Vector3, axis: Vector3): Vector3 | null {
  // where the axis line through the anchor comes closest to the ray, along the axis
  const between = anchor.clone().sub(ray.origin);
  const aligned = axis.dot(ray.direction);
  const denominator = 1 - aligned * aligned;
  if (denominator < PARALLEL) {
    return null;
  }

  const onAxis = (aligned * ray.direction.dot(between) - axis.dot(between)) / denominator;
  return anchor.clone().addScaledVector(axis, onAxis);
}
