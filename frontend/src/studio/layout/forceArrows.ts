import type {Vec3} from "../../api/types/structure";
import type {ForcesResult} from "../session/messages";

/** Kilocalories per mole in a hartree. */
export const KCAL_PER_HARTREE = 627.5095;

/** Ångströms in a bohr. */
export const ANGSTROM_PER_BOHR = 0.529177210903;

/** Length in ångströms of the largest atom force's arrow at scale 1. */
export const ATOM_ARROW = 1.5;

/** Length in ångströms of the largest molecule force's arrow at scale 1. */
export const NET_ARROW = 2.2;

/** Length in ångströms of the largest torque's arrow at scale 1. */
export const TORQUE_ARROW = 1.6;

/** A vector below this fraction of the largest gets no arrow. */
export const NEGLIGIBLE = 0.03;

/** Converts a force from hartree/bohr to kcal/mol/Å. */
export function toKcalPerAngstrom(force: number): number {
  return (force * KCAL_PER_HARTREE) / ANGSTROM_PER_BOHR;
}

export function magnitude(vector: Vec3): number {
  return Math.hypot(vector.x, vector.y, vector.z);
}

/** The largest of each kind of vector in a result, which arrows are scaled against. */
export interface Largest {
  /** Largest force on an atom, in hartree/bohr. */
  atom: number;
  /** Largest total force on a molecule, in hartree/bohr. */
  net: number;
  /** Largest torque on a molecule, in hartree. */
  torque: number;
}

/** The largest of each kind of vector in a result; zero where there are none. */
export function largest(result: ForcesResult): Largest {
  return {
    atom: Math.max(0, ...result.atoms.map(({ force }) => magnitude(force))),
    net: Math.max(0, ...result.fragments.map(({ force }) => magnitude(force))),
    torque: Math.max(0, ...result.fragments.map(({ torque }) => magnitude(torque))),
  };
}

/**
 * The arrow length in ångströms, or zero if the vector is too small to draw.
 *
 * @param biggest the largest of its kind
 * @param longest arrow length of the largest at scale 1, in ångströms
 * @param scale the user's multiplier
 */
export function arrowLength(size: number, biggest: number, longest: number, scale: number): number {
  if (!(biggest > 0) || !Number.isFinite(size) || size / biggest < NEGLIGIBLE) {
    return 0;
  }
  return (size / biggest) * longest * scale;
}
