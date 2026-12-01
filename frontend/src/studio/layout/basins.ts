import type {GridShape, Surface} from "../../render/isosurface";
import type {ElfDisplay} from "../models/PropertiesModel";
import type {BasinMessage, BasinsResult} from "../session/messages";
import {fieldSurface} from "./gridField";
import {type DecodedField, decodeFloats} from "./orbitals";

/** The electron localisation function and its basins on one grid. */
export interface DecodedBasins {
  /** The function at each point, 0 to 1. */
  values: Float32Array;
  /** Basin number (from 1) at each point, 0 for none. */
  labels: Float32Array;
  shape: GridShape;
  basins: readonly BasinMessage[];
}

/** Decoded basins, or null if absent or the data does not match the grid size. */
const decoded = new WeakMap<BasinsResult, DecodedBasins | null>();

export function decodeBasins(result: BasinsResult): DecodedBasins | null {
  if (!decoded.has(result)) {
    decoded.set(result, decode(result));
  }
  return decoded.get(result) ?? null;
}

function decode(result: BasinsResult): DecodedBasins | null {
  if (result.status !== "complete" || result.values === null || result.labels === null || result.grid === null) {
    return null;
  }

  const count = result.grid.nx * result.grid.ny * result.grid.nz;
  const values = decodeFloats(result.values, count);
  const labels = decodeFloats(result.labels, count);
  return values && labels ? { values, labels, shape: result.grid, basins: result.basins } : null;
}

/** Colours by kind of electron pair. */
export const BASIN_COLOURS: Readonly<Record<BasinMessage["kind"], string>> = {
  "lone pair": "#e0568a",
  bond: "#3ba55d",
  "multicentre bond": "#e0a030",
  unattached: "#8a8f98",
};

export function basinColour(kind: BasinMessage["kind"]): string {
  return BASIN_COLOURS[kind];
}

/** The function zeroed outside the basin, so a surface of it is bounded by the basin. */
const masked = new WeakMap<DecodedBasins, Map<number, DecodedField>>();

function within(field: DecodedBasins, id: number): DecodedField {
  let held = masked.get(field);
  if (!held) {
    held = new Map();
    masked.set(field, held);
  }
  let each = held.get(id);
  if (!each) {
    const values = new Float32Array(field.values.length);
    for (let at = 0; at < values.length; at++) {
      if (field.labels[at] === id) {
        values[at] = field.values[at] as number;
      }
    }
    each = { values, shape: field.shape };
    held.set(id, each);
  }
  return each;
}

/** Which electron pairs to show. */
export type PairsShown = Exclude<ElfDisplay, "level">;

export function pairsShown(basins: readonly BasinMessage[], which: PairsShown): BasinMessage[] {
  return basins.filter((basin) => which === "pairs" || (which === "lone" ? basin.kind === "lone pair" : basin.kind === "bond" || basin.kind === "multicentre bond"));
}

/** A basin's surface. */
export interface BasinSurface {
  basin: BasinMessage;
  /** Empty if the function never reaches the level inside the basin. */
  surface: Surface;
}

/**
 * Surfaces each basin separately, so neighbouring pairs are distinct lobes.
 *
 * @param level function value, 0 to 1
 */
export function basinSurfaces(field: DecodedBasins, level: number, which: PairsShown = "pairs"): BasinSurface[] {
  return pairsShown(field.basins, which).map((basin) => ({ basin, surface: fieldSurface(within(field, basin.id), level) }));
}

/** Names a basin such as "O lone pair" or "C–H bond", without its electron count. */
export function basinName(basin: BasinMessage, elements: ReadonlyMap<string, string>): string {
  const symbols = basin.atoms.map((id) => elements.get(id) ?? "?");
  switch (basin.kind) {
    case "lone pair":
      return `${symbols[0] ?? "?"} lone pair`;
    case "bond":
      return `${symbols.join("–")} bond`;
    case "multicentre bond":
      return `${symbols.join("–")} bond`;
    default:
      return "electron pair";
  }
}

/** Electron count of a basin, to a tenth. */
export function basinElectrons(basin: BasinMessage): string {
  return basin.population.toFixed(1);
}

/**
 * The basin of the nearest of the eight surrounding grid points that is in one, or null.
 *
 * @param x structure frame, in angstroms (likewise y, z)
 */
export function basinAt(field: DecodedBasins, x: number, y: number, z: number): BasinMessage | null {
  const { nx, ny, nz, origin, spacing } = field.shape;
  const [fx, fy, fz] = [(x - origin.x) / spacing, (y - origin.y) / spacing, (z - origin.z) / spacing];
  let nearest = Number.POSITIVE_INFINITY;
  let id = 0;
  for (const i of [Math.floor(fx), Math.floor(fx) + 1]) {
    for (const j of [Math.floor(fy), Math.floor(fy) + 1]) {
      for (const k of [Math.floor(fz), Math.floor(fz) + 1]) {
        if (i < 0 || j < 0 || k < 0 || i >= nx || j >= ny || k >= nz) {
          continue;
        }
        const label = field.labels[(k * ny + j) * nx + i] as number;
        const distance = (fx - i) ** 2 + (fy - j) ** 2 + (fz - k) ** 2;
        if (label > 0 && distance < nearest) {
          nearest = distance;
          id = label;
        }
      }
    }
  }
  return field.basins.find((basin) => basin.id === id) ?? null;
}
