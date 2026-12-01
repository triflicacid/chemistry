import {BufferAttribute, BufferGeometry, Color, LineBasicMaterial, LineSegments} from "three";

/** A square grid of lines in a plane, or nested spheres (a polar grid). */
export type GridKind = "cartesian" | "polar";

/** The plane of a square grid, named by the two scene axes that span it. */
export type GridPlane = "xy" | "xz" | "yz";

/** A plane, or all three; a polar grid has no plane. */
export type GridPlaneChoice = GridPlane | "all";

/** Distance between lines (or spheres), in angstroms. */
export const GRID_SPACING = 1;

/** How far a single-plane square grid reaches from its centre, in angstroms. */
export const GRID_EXTENT = 30;

/** Reach of each square grid when all three planes are drawn, in angstroms; smaller than {@link GRID_EXTENT} so three sheets stay legible. */
export const GRID_ALL_EXTENT = 10;

/** Radius of a polar grid's outermost sphere, in angstroms; small because each sphere is a full wireframe. */
export const GRID_SPHERE_EXTENT = 15;

/** Every how many lines or spheres a stronger one is drawn. */
export const GRID_MAJOR_EVERY = 5;

/** Angle between latitude lines, and between longitude lines, on a polar grid's spheres, in degrees. */
export const GRID_ANGLE_DEGREES = 30;

/** The planes drawn for "all", in drawing order. */
export const ALL_PLANES: readonly GridPlane[] = ["xz", "xy", "yz"];

/** Spacing of vertices along a straight line, in angstroms; lines are cut so they can fade along their length. */
const PIECE = 2;

/** Chords per circle of latitude. */
const CHORDS = 72;

/** Chords per meridian, pole to pole. */
const MERIDIAN_CHORDS = 36;

/** The colour of each scene axis, matching the axes drawn at the anchor. */
const AXIS_COLOUR = { x: 0xe41a1c, y: 0x2ca02c, z: 0x1f4fd8 } as const;

const GREY = 0x808080;

/** Opacity of a line at its strongest, from 0 to 1, by kind. */
const STRENGTH = { minor: 0.22, major: 0.5, axis: 0.9 } as const;

type Axis = keyof typeof AXIS_COLOUR;

/** A point in the scene, relative to the centre of the grid. */
export type Point = [number, number, number];

/** One short straight piece of a grid. */
export interface GridSegment {
  from: Point;
  to: Point;
  /** Opacity of each end, from 0 to 1. */
  fromAlpha: number;
  toAlpha: number;
  /** Colour as a hex number. */
  colour: number;
}

/** The scene axes a plane's two coordinates run along. */
export function axesOf(plane: GridPlane): [Axis, Axis] {
  return [plane[0] as Axis, plane[1] as Axis];
}

/**
 * How far the grid reaches from its centre, in angstroms; a polar grid ignores `choice`.
 */
export function extentOf(kind: GridKind, choice: GridPlaneChoice): number {
  if (kind === "polar") {
    return GRID_SPHERE_EXTENT;
  }
  return choice === "all" ? GRID_ALL_EXTENT : GRID_EXTENT;
}

/**
 * Opacity share at a distance from the centre, falling smoothly from 1 at the centre to 0 at `extent`.
 *
 * @param distance in angstroms
 */
export function fade(distance: number, extent: number = GRID_EXTENT): number {
  return Math.max(0, 1 - distance / extent) ** 1.5;
}

/** The scene point at coordinates `u`, `v` on the plane, with zero along the axis it does not span. */
export function onPlane(plane: GridPlane, u: number, v: number): Point {
  switch (plane) {
    case "xy":
      return [u, v, 0];
    case "xz":
      return [u, 0, v];
    default:
      return [0, u, v];
  }
}

/**
 * Works out every piece of a grid, fading towards the edge.
 * <p>
 * A square grid has a line every {@link GRID_SPACING}, a stronger one every {@link GRID_MAJOR_EVERY}, and the two
 * lines through the centre in their axes' colours.
 * <p>
 * A polar grid is nested spheres every {@link GRID_SPACING} out to {@link GRID_SPHERE_EXTENT}, stronger every
 * {@link GRID_MAJOR_EVERY}, drawn as latitude and longitude lines every {@link GRID_ANGLE_DEGREES} with the poles on the
 * scene's y axis, plus six half-axes in the axes' colours. `choice` is ignored.
 */
export function gridSegments(kind: GridKind, choice: GridPlaneChoice): GridSegment[] {
  if (kind === "polar") {
    return spherical(GRID_SPHERE_EXTENT);
  }

  const extent = extentOf(kind, choice);
  const planes = choice === "all" ? ALL_PLANES : [choice];
  return planes.flatMap((plane) => square(plane, extent));
}

function square(plane: GridPlane, extent: number): GridSegment[] {
  const [first, second] = axesOf(plane);
  const segments: GridSegment[] = [];
  const lines = Math.round(extent / GRID_SPACING);

  for (let i = -lines; i <= lines; i++) {
    const at = i * GRID_SPACING;
    const strength = i === 0 ? STRENGTH.axis : i % GRID_MAJOR_EVERY === 0 ? STRENGTH.major : STRENGTH.minor;

    // the line at a first coordinate of zero runs along the second axis, and the reverse
    const alongSecond = i === 0 ? AXIS_COLOUR[second] : GREY;
    const alongFirst = i === 0 ? AXIS_COLOUR[first] : GREY;
    for (let along = -extent; along < extent; along += PIECE) {
      const end = Math.min(along + PIECE, extent);
      segments.push(piece(onPlane(plane, at, along), onPlane(plane, at, end), strength, alongSecond, extent));
      segments.push(piece(onPlane(plane, along, at), onPlane(plane, end, at), strength, alongFirst, extent));
    }
  }
  return segments;
}

function spherical(extent: number): GridSegment[] {
  const segments: GridSegment[] = [];
  const shells = Math.round(extent / GRID_SPACING);
  const step = (GRID_ANGLE_DEGREES * Math.PI) / 180;

  for (let shell = 1; shell <= shells; shell++) {
    const radius = shell * GRID_SPACING;
    const strength = shell % GRID_MAJOR_EVERY === 0 ? STRENGTH.major : STRENGTH.minor;

    // circles of latitude, each parallel to the equator, which is the one at zero
    for (let elevation = -Math.PI / 2 + step; elevation < Math.PI / 2 - 1e-9; elevation += step) {
      const around = radius * Math.cos(elevation);
      const height = radius * Math.sin(elevation);
      for (let chord = 0; chord < CHORDS; chord++) {
        const a = (chord / CHORDS) * 2 * Math.PI;
        const b = ((chord + 1) / CHORDS) * 2 * Math.PI;
        segments.push(piece([around * Math.cos(a), height, around * Math.sin(a)], [around * Math.cos(b), height, around * Math.sin(b)], strength, GREY, extent));
      }
    }

    // lines of longitude, each a half circle from one pole to the other
    for (let longitude = 0; longitude < 2 * Math.PI - 1e-9; longitude += step) {
      for (let chord = 0; chord < MERIDIAN_CHORDS; chord++) {
        const from = meridian(radius, longitude, (chord / MERIDIAN_CHORDS) * Math.PI);
        const to = meridian(radius, longitude, ((chord + 1) / MERIDIAN_CHORDS) * Math.PI);
        segments.push(piece(from, to, strength, GREY, extent));
      }
    }
  }

  // the half-axes out from the centre, so that the sphere can be read against the scene's axes
  const directions: [Point, Axis][] = [
    [[1, 0, 0], "x"], [[-1, 0, 0], "x"],
    [[0, 1, 0], "y"], [[0, -1, 0], "y"],
    [[0, 0, 1], "z"], [[0, 0, -1], "z"],
  ];
  for (const [[x, y, z], axis] of directions) {
    for (let along = 0; along < extent; along += PIECE) {
      const end = Math.min(along + PIECE, extent);
      segments.push(piece([x * along, y * along, z * along], [x * end, y * end, z * end], STRENGTH.axis, AXIS_COLOUR[axis], extent));
    }
  }
  return segments;
}

/** The point on a sphere at `longitude` from +x and `polar` down from the +y pole, both in radians. */
function meridian(radius: number, longitude: number, polar: number): Point {
  return [radius * Math.sin(polar) * Math.cos(longitude), radius * Math.cos(polar), radius * Math.sin(polar) * Math.sin(longitude)];
}

/**
 * Snaps a point to the nearest grid point.
 *
 * @param point relative to the grid's centre, in its axes
 * @param held what the point is held to: "free", an axis such as "x", or a plane such as "xz"
 */
export function snapToGrid(kind: GridKind, choice: GridPlaneChoice, point: Point, held: string = "free"): Point {
  const free = held === "free";

  if (kind === "polar") {
    return free ? snapPolar(point) : point;
  }

  const axes: readonly string[] = free ? (choice === "all" ? ["x", "y", "z"] : axesOf(choice)) : [...held];
  const snapped: Point = [...point];
  (["x", "y", "z"] as const).forEach((axis, i) => {
    if (axes.includes(axis)) {
      snapped[i] = Math.round(point[i]! / GRID_SPACING) * GRID_SPACING;
    }
  });
  return snapped;
}

function snapPolar([x, y, z]: Point): Point {
  const radius = Math.hypot(x, y, z);
  const snappedRadius = Math.round(radius / GRID_SPACING) * GRID_SPACING;
  if (radius < 1e-9 || snappedRadius === 0) {
    return [0, 0, 0];
  }

  const step = (GRID_ANGLE_DEGREES * Math.PI) / 180;
  const elevation = Math.round(Math.asin(Math.max(-1, Math.min(1, y / radius))) / step) * step;
  const azimuth = Math.round(Math.atan2(z, x) / step) * step;
  const around = snappedRadius * Math.cos(elevation);
  return [around * Math.cos(azimuth), snappedRadius * Math.sin(elevation), around * Math.sin(azimuth)];
}

/** A piece of a line, faded by each end's distance from the centre. */
function piece(from: Point, to: Point, strength: number, colour: number, extent: number): GridSegment {
  return {
    from,
    to,
    fromAlpha: strength * fade(Math.hypot(...from), extent),
    toAlpha: strength * fade(Math.hypot(...to), extent),
    colour,
  };
}

/**
 * Builds a grid about the origin as unpickable lines; the caller disposes the geometry and material.
 * <p>
 * It is transparent, writes no depth and is drawn first, so it never hides an atom. Where planes of an "all" grid meet,
 * the shared lines are drawn twice, which is not noticeable at their opacity.
 */
export function buildGrid(kind: GridKind, choice: GridPlaneChoice): LineSegments {
  const segments = gridSegments(kind, choice);
  const positions = new Float32Array(segments.length * 6);
  const colours = new Float32Array(segments.length * 8);

  segments.forEach((segment, i) => {
    const colour = new Color(segment.colour);
    positions.set(segment.from, i * 6);
    positions.set(segment.to, i * 6 + 3);
    colours.set([colour.r, colour.g, colour.b, segment.fromAlpha], i * 8);
    colours.set([colour.r, colour.g, colour.b, segment.toAlpha], i * 8 + 4);
  });

  const geometry = new BufferGeometry();
  geometry.setAttribute("position", new BufferAttribute(positions, 3));
  geometry.setAttribute("color", new BufferAttribute(colours, 4));

  const lines = new LineSegments(geometry, new LineBasicMaterial({ vertexColors: true, transparent: true, depthWrite: false }));
  lines.renderOrder = -1;
  // as big as the scene, and always wanted
  lines.frustumCulled = false;
  lines.name = kind === "polar" ? "grid-polar" : `grid-${kind}-${choice}`;
  return lines;
}
