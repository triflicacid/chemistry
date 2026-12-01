import type {Surface} from "../../render/isosurface";

/** Lines across a surface. */
export interface ContourLines {
  /** Six numbers a segment: one end's position, then the other's. */
  positions: Float32Array;
  /** Six numbers a segment: red, green and blue (0 to 1) at each end; null if the surface has no vertex colours. */
  colours: Float32Array | null;
}

/**
 * Traces the lines where a surface crosses planes at right angles to each axis.
 *
 * @param surface triangles that do not share vertices
 * @param spacing between the planes, in the surface's units
 * @param colours red, green and blue (0 to 1) per surface vertex to carry along the lines, or null
 */
export function contourLines(surface: Surface, spacing: number, colours: Float32Array | null = null): ContourLines {
  const { positions } = surface;
  const points: number[] = [];
  const tints: number[] = [];

  for (let triangle = 0; triangle + 8 < positions.length; triangle += 9) {
    for (let axis = 0; axis < 3; axis++) {
      const along = [0, 1, 2].map((corner) => positions[triangle + corner * 3 + axis] as number);
      const first = Math.ceil(Math.min(...along) / spacing);
      const last = Math.floor(Math.max(...along) / spacing);

      for (let plane = first; plane <= last; plane++) {
        const level = plane * spacing;
        // a crossing triangle is crossed on two of its three edges
        const crossings: { at: number[]; tint: number[] }[] = [];
        for (let edge = 0; edge < 3; edge++) {
          const [a, b] = [edge, (edge + 1) % 3];
          const [ca, cb] = [along[a] as number, along[b] as number];
          if (ca < level === cb < level) {
            continue;
          }
          const t = (level - ca) / (cb - ca);
          const at = [0, 1, 2].map((dimension) => lerp(positions[triangle + a * 3 + dimension] as number, positions[triangle + b * 3 + dimension] as number, t));
          const tint = colours ? [0, 1, 2].map((channel) => lerp(colours[triangle + a * 3 + channel] as number, colours[triangle + b * 3 + channel] as number, t)) : [];
          crossings.push({ at, tint });
        }
        if (crossings.length === 2) {
          points.push(...(crossings[0] as { at: number[] }).at, ...(crossings[1] as { at: number[] }).at);
          if (colours) {
            tints.push(...(crossings[0] as { tint: number[] }).tint, ...(crossings[1] as { tint: number[] }).tint);
          }
        }
      }
    }
  }
  return { positions: Float32Array.from(points), colours: colours ? Float32Array.from(tints) : null };
}

function lerp(from: number, to: number, t: number): number {
  return from + (to - from) * t;
}
