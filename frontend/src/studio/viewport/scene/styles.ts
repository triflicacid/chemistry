import {ballRadius, type Style} from "../../../render/bonds";

/** Ball radius at each bond end in the sticks style, equal to the stick radius so they join round. */
export const STICK_JOINT = 0.15;

/** Radius in angstroms of the bead marking a hovered or selected atom where the style draws no ball. */
export const BEAD = 0.2;

/** Radius in angstroms of the invisible sphere used to pick atoms in styles that draw them small or not at all. */
export const PICK_ATOM = 0.3;

/** Radius in angstroms of the invisible cylinder used to pick bonds in those styles. */
export const PICK_BOND = 0.13;

/** Whether the style draws atoms and bonds too slight to pick directly. */
export function isThin(style: Style): boolean {
  return style === "sticks" || style === "wireframe";
}

/** Returns the radius of the ball drawn for an atom from its van der Waals radius, or zero where there is none; bonded is whether a shown bond touches it. */
export function atomRadius(radius: number, style: Style, bonded: boolean): number {
  return style === "sticks" && bonded ? STICK_JOINT : ballRadius(radius, style, bonded);
}
