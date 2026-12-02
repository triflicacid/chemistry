import {ballRadius, type Style} from "../../../render/bonds";

/** Ball radius at each bond end in the sticks style; equals the stick radius so they join round. */
export const STICK_JOINT = 0.15;

/** Radius in angstroms of the bead on a hovered or selected atom the style draws no ball for. */
export const BEAD = 0.2;

/** Radius in angstroms of the invisible sphere for picking atoms in thin styles. */
export const PICK_ATOM = 0.3;

/** Radius in angstroms of the invisible cylinder for picking bonds in thin styles. */
export const PICK_BOND = 0.13;

/** Whether the style draws atoms and bonds too slight to pick directly. */
export function isThin(style: Style): boolean {
  return style === "sticks" || style === "wireframe";
}

/** The ball radius for an atom, or zero for none; `bonded` is whether a shown bond touches it. */
export function atomRadius(radius: number, style: Style, bonded: boolean): number {
  return style === "sticks" && bonded ? STICK_JOINT : ballRadius(radius, style, bonded);
}
