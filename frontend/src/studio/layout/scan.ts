import type {Vec3} from "../../api/types/structure";
import type {ScanBond, ScanPoint, SessionState} from "../session/messages";
import {KCAL_PER_HARTREE} from "./forceArrows";

/** Energy converted to kilocalories per mole. */
export function toKcal(hartree: number): number {
  return hartree * KCAL_PER_HARTREE;
}

/** The energy to plot, in hartree. */
export function energyAt(point: ScanPoint, withOthers: boolean): number {
  return withOthers && point.energy_with_others !== null ? point.energy_with_others : point.energy;
}

/** Where every atom is, by atom. */
export function positionsOf(state: SessionState): Map<string, Vec3> {
  return new Map(state.atoms.map((atom) => [atom.id, atom.position]));
}

/** Whether a bond's scan is still valid: only its own molecule may have moved since `before`. */
export function bondDescribes(bond: ScanBond, state: SessionState, before: ReadonlyMap<string, Vec3>): boolean {
  const moved = new Set((bond.points[0]?.atoms ?? []).map((atom) => atom.id));
  if (state.atoms.length !== before.size || moved.size === 0) {
    return false;
  }

  for (const atom of state.atoms) {
    const was = before.get(atom.id);
    if (!was) {
      return false;
    }
    if (!moved.has(atom.id) && (was.x !== atom.position.x || was.y !== atom.position.y || was.z !== atom.position.z)) {
      return false;
    }
  }
  return true;
}
