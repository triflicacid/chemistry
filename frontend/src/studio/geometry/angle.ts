import type {Vec3} from "../../api/types/structure";
import type {Hold} from "./bondLength";
import {sideOf} from "./bondLength";
import type {StateIndex} from "./StateIndex";
import {heaviestFirst} from "./torsion";

/** The two atoms an angle at an atom is measured between, each bonded to it. */
export interface AnglePair {
  from: string;
  to: string;
}

/** Chooses the two atoms to measure an angle between when the user has not: the two heaviest atoms bonded to `centre`, or null if it has fewer than two. */
export function defaultPair(index: StateIndex, centre: string): AnglePair | null {
  const [from, to] = heaviestFirst(index, index.neighboursOf(centre));
  return from !== undefined && to !== undefined ? { from, to } : null;
}

/** The two neighbours an angle at `centre` is settled between. */
export function choosePair(index: StateIndex, centre: string, chosen: { from?: string; to?: string }): AnglePair | null {
  const neighbours = heaviestFirst(index, index.neighboursOf(centre));
  const from = chosen.from !== undefined && neighbours.includes(chosen.from) ? chosen.from : neighbours[0];
  const to = chosen.to !== undefined && chosen.to !== from && neighbours.includes(chosen.to) ? chosen.to : neighbours.find((id) => id !== from);
  return from !== undefined && to !== undefined ? { from, to } : null;
}

/** Measures the angle at `centre` between two points, in degrees from 0 to 180. */
export function angleAt(from: Vec3, centre: Vec3, to: Vec3): number {
  const a = { x: from.x - centre.x, y: from.y - centre.y, z: from.z - centre.z };
  const b = { x: to.x - centre.x, y: to.y - centre.y, z: to.z - centre.z };
  const cosine = (a.x * b.x + a.y * b.y + a.z * b.z) / (Math.hypot(a.x, a.y, a.z) * Math.hypot(b.x, b.y, b.z));
  return (Math.acos(Math.max(-1, Math.min(1, cosine))) * 180) / Math.PI;
}

/** The unit axis an angle opens about: `from` × `to` (arm directions), any perpendicular if collinear. */
export function planeNormal(from: Vec3, to: Vec3): Vec3 {
  const cross = { x: from.y * to.z - from.z * to.y, y: from.z * to.x - from.x * to.z, z: from.x * to.y - from.y * to.x };
  const length = Math.hypot(cross.x, cross.y, cross.z);
  if (length >= 1e-9 * Math.hypot(from.x, from.y, from.z) * Math.hypot(to.x, to.y, to.z)) {
    return { x: cross.x / length, y: cross.y / length, z: cross.z / length };
  }

  // crossing with the axis the arm points least along cannot give a zero vector
  const [ax, ay, az] = [Math.abs(to.x), Math.abs(to.y), Math.abs(to.z)];
  const least = ax <= ay && ax <= az ? { x: 1, y: 0, z: 0 } : ay <= az ? { x: 0, y: 1, z: 0 } : { x: 0, y: 0, z: 1 };
  const other = { x: to.y * least.z - to.z * least.y, y: to.z * least.x - to.x * least.z, z: to.x * least.y - to.y * least.x };
  const size = Math.hypot(other.x, other.y, other.z);
  return { x: other.x / size, y: other.y / size, z: other.z / size };
}

/**
 * Finds the side of an angle that stays put when it changes.
 *
 * @param hold which atom stays: `first` is the pair's `from`, `second` its `to`
 * @returns the held arm's side atoms, bonds and arm atom; null if neither is held or the arm is in a ring
 */
export function heldArm(index: StateIndex, centre: string, pair: AnglePair, hold: Hold): { atoms: Set<string>; bonds: Set<string>; anchor: string } | null {
  if (hold === "both") {
    return null;
  }
  const anchor = hold === "first" ? pair.from : pair.to;
  const bond = index.bondsOf(centre).find((each) => each.first === anchor || each.second === anchor);
  const atoms = bond && sideOf(index, bond, anchor);
  if (!atoms) {
    return null;
  }
  const bonds = new Set<string>();
  for (const id of atoms) {
    index.bondsOf(id).forEach((next) => atoms.has(next.first) && atoms.has(next.second) && bonds.add(next.id));
  }
  return { atoms, bonds, anchor };
}

/** Finds the atoms an angle change would move, or null if a bond that would swing is in a ring; `hold` is `first` (`from`) or `second` (`to`). */
export function angleMovers(index: StateIndex, centre: string, pair: AnglePair, hold: Hold): Set<string> | null {
  const moved = new Set<string>();
  for (const [arm, stays] of [[pair.from, "first"], [pair.to, "second"]] as const) {
    if (hold === stays) {
      continue;
    }
    const bond = index.bondsOf(centre).find((each) => each.first === arm || each.second === arm);
    const side = bond && sideOf(index, bond, arm);
    if (!side) {
      return null;
    }
    side.forEach((id) => moved.add(id));
  }
  return moved;
}
