import {Color} from "three";
import {diverging, NEUTRAL_COLOUR} from "../../render/scale";
import type {PlaneResult} from "../session/messages";
import {autoLimit} from "./esp";
import {sampleGrid} from "./gridField";
import {type DecodedField, decodeFloats, type DrawnOrbital} from "./orbitals";

/** The axis a slice plane is at right angles to. */
export type SliceAxis = "x" | "y" | "z";

/** Colour of the greatest value on a scale that does not go below zero, such as electron density. */
export const SEQUENTIAL_COLOUR = "#16508f";

/** Most samples along a side of the slice, beyond what the eye can tell apart. */
const MOST_SAMPLES = 400;

/** Samples taken across each grid cell, so the picture is smoother than the grid. */
const PER_CELL = 4;

/** Contour lines on each side of zero, or in total for a field with no negative side. */
const CONTOUR_COUNT = 8;

/** Steps the colour scales are cut into. */
const STEPS = 256;

/** A point in the molecule's own frame, in angstroms. */
export interface Corner {
  x: number;
  y: number;
  z: number;
}

/** A field sampled on a plane. */
export interface SliceSamples {
  /** Value at each sample, running along the first of the plane's two axes fastest; NaN where there is none. */
  values: Float32Array;
  /** Samples along the first axis and along the second. */
  width: number;
  height: number;
  /** Corners of the plane in the order low-low, high-low, high-high, low-high on the first and second axes. */
  corners: [Corner, Corner, Corner, Corner];
}

/** A slice ready to draw: a picture of the field on a plane and its contour lines. */
export interface SliceDrawing {
  /** Red, green, blue and alpha of each sample, 0 to 255, in sample order. */
  pixels: Uint8ClampedArray;
  width: number;
  height: number;
  corners: [Corner, Corner, Corner, Corner];
  /** Ends of each contour segment as pairs of points in samples; empty if there are none. */
  contours: Float32Array;
  /** Magnitude at which the colour is strongest, in electrons per cubic bohr. */
  limit: number;
}

/**
 * Samples a field on a plane at right angles to an axis, across the whole grid.
 *
 * @param fraction position along the field's extent in that axis, from 0 to 1
 */
export function sliceSamples(field: DecodedField, axis: SliceAxis, fraction: number): SliceSamples {
  const { shape } = field;
  const counts = { x: shape.nx, y: shape.ny, z: shape.nz };
  // the plane's two axes are the other two, in the order that goes round: x then y, y then z, z then x
  const across: [SliceAxis, SliceAxis] = axis === "z" ? ["x", "y"] : axis === "x" ? ["y", "z"] : ["z", "x"];
  const origin = shape.origin;
  const extent = (of: SliceAxis) => (counts[of] - 1) * shape.spacing;
  const samplesAlong = (of: SliceAxis) => Math.min(MOST_SAMPLES, (counts[of] - 1) * PER_CELL + 1);

  const width = samplesAlong(across[0]);
  const height = samplesAlong(across[1]);
  const at = origin[axis] + Math.min(1, Math.max(0, fraction)) * extent(axis);

  const place = (u: number, v: number): Corner => {
    const point: Corner = { x: 0, y: 0, z: 0 };
    point[axis] = at;
    point[across[0]] = origin[across[0]] + u * extent(across[0]);
    point[across[1]] = origin[across[1]] + v * extent(across[1]);
    return point;
  };

  const values = new Float32Array(width * height);
  for (let j = 0; j < height; j++) {
    for (let i = 0; i < width; i++) {
      const point = place(i / (width - 1), j / (height - 1));
      values[j * width + i] = sampleGrid(field.values, shape, point.x, point.y, point.z);
    }
  }
  return { values, width, height, corners: [place(0, 0), place(1, 0), place(1, 1), place(0, 1)] };
}

/** Each field's scale limit, cached by signedness. */
const limits = new WeakMap<DecodedField, Map<boolean, number>>();

/**
 * How far from zero the colours reach.
 *
 * @param signed whether the field has both signs, so the scale goes either side of zero
 */
export function sliceLimit(field: DecodedField, signed: boolean): number {
  let held = limits.get(field);
  if (!held) {
    held = new Map();
    limits.set(field, held);
  }
  const known = held.get(signed);
  if (known !== undefined) {
    return known;
  }

  const sizes = Float32Array.from(field.values, (value) => (Number.isFinite(value) ? Math.abs(value) : 0)).sort();
  const limit = Math.max(signed ? 1.0e-4 : 1.0e-3, sizes[Math.min(sizes.length - 1, Math.floor(sizes.length * 0.99))] ?? 0);
  held.set(signed, limit);
  return limit;
}

/** The scales as tables of red, green and blue. */
const SIGNED_TABLE = Array.from({ length: 2 * STEPS + 1 }, (_, i) => new Color(diverging((i - STEPS) / STEPS, 1)));
const SEQUENTIAL_TABLE = sequentialTable(SEQUENTIAL_COLOUR);

/** Tables for non-default tints, built on first use. */
const TINTED_TABLES = new Map<string, Color[]>();

/** A colour table from near white to the hex `tint`. */
function sequentialTable(tint: string): Color[] {
  return Array.from({ length: STEPS + 1 }, (_, i) => new Color(NEUTRAL_COLOUR).lerp(new Color(tint), i / STEPS));
}

/** The table for a hex `tint`, or the default deep blue if undefined. */
function tableFor(tint: string | undefined): Color[] {
  if (tint === undefined || tint === SEQUENTIAL_COLOUR) {
    return SEQUENTIAL_TABLE;
  }
  let table = TINTED_TABLES.get(tint);
  if (!table) {
    table = sequentialTable(tint);
    TINTED_TABLES.set(tint, table);
  }
  return table;
}

/**
 * Colours the samples of a slice: a never-negative field runs near white to deep blue, rising faster at the low end so density tails show;
 * a signed one runs blue above zero and red below. Samples with no value stay clear.
 *
 * @param signed whether the field has both signs
 * @param limit magnitude at which the colour is strongest
 * @param tint hex colour of the strongest part of a non-negative field; the default deep blue if undefined
 */
export function sliceColours(values: ArrayLike<number>, signed: boolean, limit: number, tint?: string): Uint8ClampedArray {
  const table = tableFor(tint);
  const pixels = new Uint8ClampedArray(values.length * 4);
  for (let at = 0; at < values.length; at++) {
    const value = values[at] as number;
    if (Number.isNaN(value) || !(limit > 0)) {
      continue;
    }
    const colour = signed
      ? (SIGNED_TABLE[Math.round((Math.max(-1, Math.min(1, value / limit)) + 1) * STEPS)] as Color)
      : (table[Math.round(Math.sqrt(Math.max(0, Math.min(1, value / limit))) * STEPS)] as Color);
    pixels[at * 4] = Math.round(colour.r * 255);
    pixels[at * 4 + 1] = Math.round(colour.g * 255);
    pixels[at * 4 + 2] = Math.round(colour.b * 255);
    pixels[at * 4 + 3] = 255;
  }
  return pixels;
}

/**
 * The values of the contour lines: evenly spaced either side of zero for a signed field, and closer together at the low end for a
 * never-negative one, to match the colours.
 *
 * @param limit magnitude at which the colour is strongest
 */
export function contourLevels(signed: boolean, limit: number): number[] {
  const levels: number[] = [];
  for (let step = 1; step <= CONTOUR_COUNT; step++) {
    const level = signed ? (limit * step) / CONTOUR_COUNT : limit * (step / CONTOUR_COUNT) ** 2;
    levels.push(level);
    if (signed) {
      levels.push(-level);
    }
  }
  return levels;
}

/**
 * Finds the lines along which a field has each value, by marching squares.
 *
 * @param values the samples, running along the first axis fastest
 * @returns four numbers per segment, the first-axis and second-axis position of one end then the other, in samples from 0 to `width - 1` and 0 to `height - 1`
 */
export function contourSegments(values: ArrayLike<number>, width: number, height: number, levels: readonly number[]): Float32Array {
  const segments: number[] = [];
  for (const level of levels) {
    for (let j = 0; j + 1 < height; j++) {
      for (let i = 0; i + 1 < width; i++) {
        const a = values[j * width + i] as number;
        const b = values[j * width + i + 1] as number;
        const c = values[(j + 1) * width + i + 1] as number;
        const d = values[(j + 1) * width + i] as number;
        if (Number.isNaN(a + b + c + d)) {
          continue;
        }

        // the corners at or above the level, as bits: a is the low corner on both axes, then round the square
        const pattern = (a >= level ? 1 : 0) | (b >= level ? 2 : 0) | (c >= level ? 4 : 0) | (d >= level ? 8 : 0);
        if (pattern === 0 || pattern === 15) {
          continue;
        }

        const along = (from: number, to: number) => (level - from) / (to - from);
        // where the line crosses each edge: the bottom (a to b), the right (b to c), the top (d to c) and the left (a to d)
        const edges: [number, number][] = [
          [i + along(a, b), j],
          [i + 1, j + along(b, c)],
          [i + along(d, c), j + 1],
          [i, j + along(a, d)],
        ];
        for (const [from, to] of JOINS[pattern] as readonly (readonly [number, number])[]) {
          segments.push(...(edges[from] as [number, number]), ...(edges[to] as [number, number]));
        }
      }
    }
  }
  return Float32Array.from(segments);
}

/** For each pattern of corners at or above the level, the pairs of edges a segment joins; saddles are drawn as two separate corners. */
const JOINS: readonly (readonly (readonly [number, number])[])[] = [
  [],
  [[3, 0]],
  [[0, 1]],
  [[3, 1]],
  [[1, 2]],
  [
    [3, 0],
    [1, 2],
  ],
  [[0, 2]],
  [[3, 2]],
  [[2, 3]],
  [[0, 2]],
  [
    [0, 1],
    [2, 3],
  ],
  [[1, 2]],
  [[3, 1]],
  [[0, 1]],
  [[3, 0]],
  [],
];

/**
 * Makes a drawing of a field on a plane.
 *
 * @param fraction position along the field's extent in the axis, from 0 to 1
 * @param signed whether the field has both signs
 * @param tint hex colour of the strongest part of a non-negative field; the default deep blue if undefined
 */
export function sliceDrawing(field: DecodedField, axis: SliceAxis, fraction: number, signed: boolean, contours: boolean, tint?: string): SliceDrawing {
  const samples = sliceSamples(field, axis, fraction);
  const limit = sliceLimit(field, signed);
  return {
    pixels: sliceColours(samples.values, signed, limit, tint),
    width: samples.width,
    height: samples.height,
    corners: samples.corners,
    contours: contours ? contourSegments(samples.values, samples.width, samples.height, contourLevels(signed, limit)) : new Float32Array(0),
    limit,
  };
}

/** The electrostatic potential on a plane, decoded. */
export interface DecodedPlane extends SliceSamples {
  /** The axis the plane is at right angles to. */
  axis: SliceAxis;
}

/** Decoded planes, per result. */
const decodedPlanes = new WeakMap<PlaneResult, DecodedPlane | null>();

/** The potential and plane position, or null if there is none or it does not match the plane's size. */
export function decodePlane(result: PlaneResult): DecodedPlane | null {
  if (!decodedPlanes.has(result)) {
    const values = result.status === "complete" && result.potential !== null && result.corners?.length === 4 ? decodeFloats(result.potential, result.width * result.height) : null;
    decodedPlanes.set(result, values && result.corners ? { values, width: result.width, height: result.height, corners: result.corners as DecodedPlane["corners"], axis: result.axis } : null);
  }
  return decodedPlanes.get(result) ?? null;
}

/**
 * Makes a drawing of the potential on a plane, coloured red below zero and blue above as on a surface.
 *
 * @returns the drawing, whose limit is in hartree per elementary charge
 */
export function planeDrawing(plane: DecodedPlane, contours: boolean): SliceDrawing {
  const limit = autoLimit(plane.values);
  return {
    pixels: sliceColours(plane.values, true, limit),
    width: plane.width,
    height: plane.height,
    corners: plane.corners,
    contours: contours ? contourSegments(plane.values, plane.width, plane.height, contourLevels(true, limit)) : new Float32Array(0),
    limit,
  };
}

/**
 * The potential at a point in the molecule's frame, interpolated between the plane's samples; NaN if the point is off the plane's rectangle.
 */
export function planeValueAt(plane: DecodedPlane, x: number, y: number, z: number): number {
  const [low, along, , up] = plane.corners;
  const across = (to: Corner) => ({ x: to.x - low.x, y: to.y - low.y, z: to.z - low.z });
  const [u, v] = [across(along), across(up)];
  const at = { x: x - low.x, y: y - low.y, z: z - low.z };
  const fraction = (axis: Corner) => (at.x * axis.x + at.y * axis.y + at.z * axis.z) / (axis.x ** 2 + axis.y ** 2 + axis.z ** 2);
  const [fu, fv] = [fraction(u), fraction(v)];
  // a point a little off the plane is taken to be on it, but not one off the edge of it
  if (!(fu >= 0 && fu <= 1 && fv >= 0 && fv <= 1)) {
    return Number.NaN;
  }

  const [column, row] = [fu * (plane.width - 1), fv * (plane.height - 1)];
  const [i, j] = [Math.min(Math.floor(column), plane.width - 2), Math.min(Math.floor(row), plane.height - 2)];
  const [di, dj] = [column - i, row - j];
  const at4 = (a: number, b: number) => plane.values[b * plane.width + a] as number;
  return (1 - dj) * ((1 - di) * at4(i, j) + di * at4(i + 1, j)) + dj * ((1 - di) * at4(i, j + 1) + di * at4(i + 1, j + 1));
}

/** Each orbital's amplitude and probability fields, built once. */
const orbitalFields = new WeakMap<Float32Array, { amplitude?: DecodedField; probability?: DecodedField }>();

/**
 * Makes a field a slice can show of one of the drawn orbitals, or null if none is drawn.
 *
 * @param index position among the drawn, clamped to the ones there are
 * @param probability whether to show the never-negative squared amplitude instead of the signed amplitude
 */
export function orbitalSliceField(drawn: readonly Pick<DrawnOrbital, "field">[], index: number, probability: boolean): DecodedField | null {
  const picked = drawn[Math.max(0, Math.min(index, drawn.length - 1))];
  if (!picked) {
    return null;
  }

  const { values, shape } = picked.field;
  const held = orbitalFields.get(values) ?? {};
  orbitalFields.set(values, held);
  if (probability) {
    held.probability ??= { values: Float32Array.from(values, (value) => value * value), shape };
    return held.probability;
  }
  held.amplitude ??= { values, shape };
  return held.amplitude;
}

/** A CSS gradient from the colour of zero to the strongest, for a legend of a never-negative field. */
export function sequentialGradient(): string {
  return `linear-gradient(to right, ${NEUTRAL_COLOUR}, ${SEQUENTIAL_COLOUR})`;
}
