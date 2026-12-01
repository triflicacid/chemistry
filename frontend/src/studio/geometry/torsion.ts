import type {Vec3} from "../../api/types/structure";
import {ELEMENTS} from "./elements";
import type {StateIndex} from "./StateIndex";

/** The atoms a torsion about a bond is measured between: one bonded to each end, which with the bond's two atoms make four. */
export interface Reference {
  /** The atom bonded to the bond's first atom. */
  first: string;
  /** The atom bonded to the bond's second atom. */
  second: string;
}

/** Finds the atoms a torsion about a bond could be measured from at one end, heaviest first; the session checks the choice. */
export function referencesAt(index: StateIndex, bond: { first: string; second: string }, end: "first" | "second"): string[] {
  const far = end === "first" ? bond.second : bond.first;
  return heaviestFirst(index, index.neighboursOf(bond[end]).filter((id) => id !== far));
}

/** Puts atoms in order of weight, heaviest element first, ties in the order given. */
export function heaviestFirst(index: StateIndex, ids: readonly string[]): string[] {
  const number = (id: string) => ELEMENTS.indexOf(index.atoms.get(id)?.element ?? "") + 1;
  return ids
    .map((id, place) => ({ id, place }))
    .sort((a, b) => number(b.id) - number(a.id) || a.place - b.place)
    .map(({ id }) => id);
}

/** Chooses the heaviest atom bonded to each end of a bond to measure a torsion between, or null if an end has nothing else bonded. */
export function defaultReference(index: StateIndex, bond: { first: string; second: string }): Reference | null {
  const [first] = referencesAt(index, bond, "first");
  const [second] = referencesAt(index, bond, "second");
  return first !== undefined && second !== undefined ? { first, second } : null;
}

/**
 * Measures a torsion: the angle between two planes that meet at a bond, as seen along it.
 * It is positive when, looking along the bond from `b` to `c`, the far atom `d` is clockwise of the near atom `a`.
 *
 * @param a the atom bonded to `b`
 * @param d the atom bonded to `c`
 * @returns degrees, above -180 and up to 180
 */
export function torsion(a: Vec3, b: Vec3, c: Vec3, d: Vec3): number {
  const ab = minus(b, a);
  const bc = minus(c, b);
  const cd = minus(d, c);
  const n1 = cross(ab, bc);
  const n2 = cross(bc, cd);
  const along = unit(bc);
  const x = dot(n1, n2);
  const y = dot(cross(n1, n2), along);
  return (Math.atan2(y, x) * 180) / Math.PI;
}

function minus(a: Vec3, b: Vec3): Vec3 {
  return { x: a.x - b.x, y: a.y - b.y, z: a.z - b.z };
}

function dot(a: Vec3, b: Vec3): number {
  return a.x * b.x + a.y * b.y + a.z * b.z;
}

function cross(a: Vec3, b: Vec3): Vec3 {
  return { x: a.y * b.z - a.z * b.y, y: a.z * b.x - a.x * b.z, z: a.x * b.y - a.y * b.x };
}

function unit(v: Vec3): Vec3 {
  const length = Math.hypot(v.x, v.y, v.z);
  return { x: v.x / length, y: v.y / length, z: v.z / length };
}
