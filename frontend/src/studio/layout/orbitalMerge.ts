import {type GridShape, isosurface, type Surface} from "../../render/isosurface";
import type {LevelBy, OrbitalColouring} from "../models/OrbitalModel";
import {sampleGrid} from "./gridField";
import {amplitudeForShare, type DrawnOrbital, massLevel, nearestToGap} from "./orbitals";
import {
    characterColour,
    CORE_SHELL,
    EMPTY_CORE_SHELL,
    EMPTY_OUTER_SHELL,
    energyColour,
    isRole,
    NEGATIVE_LOBE,
    OUTER_SHELL,
    POSITIVE_LOBE,
    roleColour
} from "./orbitalColours";

/** One surface of several orbitals merged, with its colour. */
export interface MergedPart {
  surface: Surface;
  /** Red, green and blue of each vertex from 0 to 1, or null to draw the whole surface in {@link colour}. */
  colours: Float32Array | null;
  colour: string;
  opacity: number;
}

/** How the surface of the union of several orbitals is drawn. */
export interface UnionOptions {
  levelBy: LevelBy;
  /** Orbital value at the surface when levelling by isovalue. */
  isovalue: number;
  /** Percentage of each orbital the surface holds when levelling by share. */
  share: number;
  colouring: OrbitalColouring;
  opacity: number;
}

/** Opacity of the outer shell relative to the core. */
const OUTER_OPACITY = 0.55;

/** A key shared by orbitals on the same grid that are both filled or both empty. */
function groupKey(orbital: DrawnOrbital): string {
  return `${gridKey(orbital.field.shape)}|${orbital.occupied}`;
}

/** A key shared by grids in the same place with the same points. */
function gridKey(shape: GridShape): string {
  return `${shape.nx},${shape.ny},${shape.nz},${shape.spacing},${shape.origin.x},${shape.origin.y},${shape.origin.z}`;
}

/**
 * Groups orbital positions by shared grid, since only orbitals on the same points can merge; filled and empty are kept apart because one is
 * where electrons are and the other where they would go.
 */
function byGrid(orbitals: readonly DrawnOrbital[]): number[][] {
  const groups = new Map<string, number[]>();
  orbitals.forEach((orbital, at) => {
    const key = groupKey(orbital);
    groups.set(key, [...(groups.get(key) ?? []), at]);
  });
  return [...groups.values()];
}

/**
 * Merges orbitals into one probability, the sum of squared amplitudes weighted by occupation, drawn as a core shell holding half and an outer
 * shell holding the share.
 *
 * @param share percentage of the whole the outer shell holds
 * @param opacity of the core; the outer shell is a fraction of it
 * @param colouring energy colours by the group's mean; type or class by the orbital nearest the gap; otherwise by filled or empty
 */
export function mergeSummed(orbitals: readonly DrawnOrbital[], share: number, opacity: number, colouring: OrbitalColouring = "phase"): MergedPart[] {
  const parts: MergedPart[] = [];
  for (const group of byGrid(orbitals)) {
    const { shape } = (orbitals[group[0] as number] as DrawnOrbital).field;
    const sum = new Float32Array((orbitals[group[0] as number] as DrawnOrbital).field.values.length);
    for (const at of group) {
      const { field, weight } = orbitals[at] as DrawnOrbital;
      for (let point = 0; point < sum.length; point++) {
        const value = field.values[point] as number;
        sum[point] = (sum[point] as number) + weight * value * value;
      }
    }

    // the shells of the filled orbitals are warm, and of the empty cool, since they are where electrons are and where they would go
    const first = orbitals[group[0] as number] as DrawnOrbital;
    const meanFromGap = group.reduce((sum, at) => sum + (orbitals[at] as DrawnOrbital).fromGapEv, 0) / group.length;
    const nearest = orbitals[group[nearestToGap(group.map((at) => orbitals[at] as DrawnOrbital))] as number] as DrawnOrbital;
    const [core, outer] =
      colouring === "energy"
        ? [energyColour(first.occupied, meanFromGap), energyColour(first.occupied, meanFromGap)]
        : isRole(colouring)
          ? [roleColour(colouring, nearest.offset, nearest.spin), roleColour(colouring, nearest.offset, nearest.spin)]
          : first.occupied
        ? [CORE_SHELL, OUTER_SHELL]
        : [EMPTY_CORE_SHELL, EMPTY_OUTER_SHELL];
    const shells = share > 50 ? [{ share: 50, colour: core, opacity }, { share, colour: outer, opacity: opacity * OUTER_OPACITY }] : [{ share, colour: core, opacity }];
    for (const shell of shells) {
      const level = massLevel(sum, shell.share / 100);
      if (level > 0) {
        parts.push({ surface: isosurface(sum, shape, level), colours: null, colour: shell.colour, opacity: Math.min(1, shell.opacity) });
      }
    }
  }
  return parts;
}

/**
 * Merges orbitals into one surface wherever any reaches its own level; each is divided by its level first so diffuse orbitals count as much as
 * compact ones. Each part takes the colour of the orbital largest there, by sign for phase so opposite lobes keep their blue and red.
 *
 * @param orbitals the hue of each is by its place in this list
 */
export function mergeUnion(orbitals: readonly DrawnOrbital[], options: UnionOptions): MergedPart[] {
  const parts: MergedPart[] = [];
  for (const group of byGrid(orbitals)) {
    const { shape, values } = (orbitals[group[0] as number] as DrawnOrbital).field;

    // each orbital's amplitude as a multiple of its own level, which is where it reaches the surface at one
    const members = group.flatMap((at) => {
      const { field, pi } = orbitals[at] as DrawnOrbital;
      const level = options.levelBy === "share" ? amplitudeForShare(field.values, options.share / 100) : options.isovalue;
      return level > 0 ? [{ at, pi, signed: field.values, scaled: Float32Array.from(field.values, (value) => Math.abs(value) / level) }] : [];
    });
    if (members.length === 0) {
      continue;
    }

    const union = new Float32Array(values.length);
    for (const { scaled } of members) {
      for (let point = 0; point < union.length; point++) {
        union[point] = Math.max(union[point] as number, scaled[point] as number);
      }
    }

    const surface = isosurface(union, shape, 1);
    const colours = new Float32Array(surface.positions.length);
    // by sign the colour is found at each vertex, from the orbital that is largest there; otherwise it belongs to that orbital throughout
    const tints = members.map(({ at, pi }) => {
      const orbital = orbitals[at] as DrawnOrbital;
      const colour =
        options.colouring === "character"
          ? characterColour(pi)
          : options.colouring === "energy"
            ? energyColour(orbital.occupied, orbital.fromGapEv)
            : isRole(options.colouring)
              ? roleColour(options.colouring, orbital.offset, orbital.spin)
              : NEGATIVE_LOBE;
      return hexToUnit(colour);
    });
    const positive = hexToUnit(POSITIVE_LOBE);
    const negative = hexToUnit(NEGATIVE_LOBE);
    for (let vertex = 0; vertex < surface.positions.length; vertex += 3) {
      const [x, y, z] = [surface.positions[vertex] as number, surface.positions[vertex + 1] as number, surface.positions[vertex + 2] as number];
      let owner = 0;
      let largest = Number.NEGATIVE_INFINITY;
      members.forEach(({ scaled }, member) => {
        const here = sampleGrid(scaled, shape, x, y, z);
        if (here > largest) {
          largest = here;
          owner = member;
        }
      });
      const tint =
        options.colouring === "phase" ? (sampleGrid((members[owner] as (typeof members)[number]).signed, shape, x, y, z) >= 0 ? positive : negative) : (tints[owner] as [number, number, number]);
      colours[vertex] = tint[0];
      colours[vertex + 1] = tint[1];
      colours[vertex + 2] = tint[2];
    }
    parts.push({ surface, colours, colour: POSITIVE_LOBE, opacity: options.opacity });
  }
  return parts;
}

/** Splits `#rrggbb` into red, green and blue, each 0 to 1. */
function hexToUnit(hex: string): [number, number, number] {
  return [1, 3, 5].map((at) => parseInt(hex.slice(at, at + 2), 16) / 255) as [number, number, number];
}
