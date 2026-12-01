import {type Ray, Vector3} from "three";

/** What a dragged atom is held to: anywhere in the view plane, one axis, or one plane. */
export type Constraint = "free" | "x" | "y" | "z" | "xy" | "yz" | "xz";

/** What each three.js translate handle holds a move to, by handle name; the middle one is free. */
const CONSTRAINT_OF_HANDLE: Readonly<Record<string, Constraint>> = {
  X: "x",
  Y: "y",
  Z: "z",
  XY: "xy",
  YZ: "yz",
  XZ: "xz",
  XYZ: "free",
};

/**
 * What a three.js handle name such as `X`, `XZ` or `XYZ` holds a move to; null for none or for a handle that is not a translate one, such as a rotate handle.
 */
export function constraintOfHandle(handle: string | null): Constraint | null {
  return (handle && CONSTRAINT_OF_HANDLE[handle]) || null;
}

/** Minimum |ray·normal| below which a ray counts as parallel to what it should meet. */
const PARALLEL = 1e-6;

/** The direction of each axis a constraint is named for, in the frame the drag is measured in. */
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
 * Where a pointer ray meets what an atom is constrained to.
 *
 * @param anchor a point the constraint passes through; the atom's position when the constraint starts
 * @param viewDirection the way the camera looks; free movement is perpendicular to it
 * @param basis axis directions; the ray, anchor and view direction must be in the same frame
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
 * Where an atom is after a drag, given where the ray met the constraint at the start and now.
 *
 * The atom keeps its offset from the pointer, so grabbing it off-centre does not make it jump.
 *
 * @param before where the ray met the constraint at the start, from {@link pointOnConstraint}
 * @param start where the atom was at the start
 */
export function dragged(before: Vector3, now: Vector3, start: Vector3): Vector3 {
  return start.clone().add(now).sub(before);
}

/**
 * The constraint a key press asks for: a letter holds to that axis, and shift to the plane perpendicular to it.
 * Pressing the constraint already in force frees the atom.
 *
 * @param key the letter, in either case
 * @returns the constraint; null if the key asks for none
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
  // closest approach of the axis line through the anchor and the ray, as a parameter along the axis
  const between = anchor.clone().sub(ray.origin);
  const aligned = axis.dot(ray.direction);
  const denominator = 1 - aligned * aligned;
  if (denominator < PARALLEL) {
    return null;
  }

  const onAxis = (aligned * ray.direction.dot(between) - axis.dot(between)) / denominator;
  return anchor.clone().addScaledVector(axis, onAxis);
}
