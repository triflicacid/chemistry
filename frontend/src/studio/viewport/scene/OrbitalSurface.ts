import {
    BoxGeometry,
    BufferGeometry,
    DoubleSide,
    EdgesGeometry,
    Float32BufferAttribute,
    Group,
    LineBasicMaterial,
    LineSegments,
    Mesh,
    MeshStandardMaterial,
} from "three";
import {disposeMaterials} from "../../../render/dispose";
import {isosurface, type Surface} from "../../../render/isosurface";
import type {Stage} from "../../../render/stage";
import {amplitudeForShare, type DecodedField, type DrawnOrbital} from "../../layout/orbitals";
import {
    characterColour,
    CORE_SHELL,
    energyColour,
    isRole,
    NEGATIVE_LOBE,
    OUTER_SHELL,
    POSITIVE_LOBE,
    roleColour
} from "../../layout/orbitalColours";
import {mergeSummed, mergeUnion} from "../../layout/orbitalMerge";
import {contourLines} from "../../layout/contours";
import type {LevelBy, OrbitalColouring, OrbitalCombine, OrbitalDisplay, OrbitalStyle} from "../../models/OrbitalModel";
import type {MoleculeScene} from "./MoleculeScene";

export {CORE_SHELL, NEGATIVE_LOBE, OUTER_SHELL, POSITIVE_LOBE};

/** How an orbital is drawn. */
export interface OrbitalOptions {
  /** The orbital's value at its surface. */
  isovalue: number;
  /** Surface opacity, 0 to 1. */
  opacity: number;
  /** What colours the surfaces: the sign of each lobe, or what the orbital is made of regardless of sign. */
  colouring: OrbitalColouring;
  /** Whether to also draw the box the values were computed in. */
  debug: boolean;
  /** Whether to draw the signed amplitude as lobes or the probability as shells. */
  display: OrbitalDisplay;
  /** How the lobe level is chosen. */
  levelBy: LevelBy;
  /** Percentage of the orbital the surface holds; used when the level is chosen by share, and always for shells. */
  share: number;
  /** How several orbitals are shown when more than one is drawn. */
  combine: OrbitalCombine;
  /** Whether surfaces are solid skins or outlines. */
  style: OrbitalStyle;
}

/** Spacing in ångström between the outline planes, shared by every surface so their lines align. */
const OUTLINE_SPACING = 0.5;

/** What drawing an orbital produced, reported in debugging. */
export interface OrbitalDrawn {
  /** Triangle count of the positive lobes. */
  positive: number;
  /** Triangle count of the negative lobes. */
  negative: number;
}

/** A molecular orbital drawn as positive and negative lobe surfaces, kept in the molecule's group so they move with it. */
export class OrbitalSurface {
  private marks: Group | null = null;
  /** Whether the surfaces being drawn are outlines. */
  private outline = false;

  constructor(
    private readonly stage: Stage,
    private readonly scene: MoleculeScene,
  ) {}

  /** Drops the reference once the molecule's group has been cleared. */
  forget(): void {
    this.marks = null;
  }

  /**
   * Redraws the orbitals, which have values on grids in the molecule's frame and may span several molecules; none draws none.
   *
   * @returns the total triangle counts of the lobes, or null if nothing was drawn
   */
  show(orbitals: readonly DrawnOrbital[], options: OrbitalOptions): OrbitalDrawn | null {
    const { content } = this.scene;
    if (this.marks) {
      content.remove(this.marks);
      disposeGeometry(this.marks);
      disposeMaterials(this.marks);
      this.marks = null;
    }

    this.outline = options.style === "outline";
    let drawn: OrbitalDrawn | null = null;
    if (orbitals.length > 0) {
      const marks = new Group();
      drawn = { positive: 0, negative: 0 };
      // merging only makes sense for more than one orbital
      const merged = orbitals.length > 1 && options.combine !== "separate";
      if (merged) {
        const parts = options.combine === "sum" ? mergeSummed(orbitals, options.share, options.opacity, options.colouring) : mergeUnion(orbitals, options);
        for (const part of parts) {
          marks.add(this.lobe(part.surface, part.colour, part.opacity, part.colours));
          drawn.positive += part.surface.positions.length / 9;
        }
        if (options.debug) {
          const boxed = new Set<string>();
          for (const { field } of orbitals) {
            const key = `${field.shape.nx},${field.shape.ny},${field.shape.nz},${field.shape.origin.x},${field.shape.origin.y},${field.shape.origin.z}`;
            if (!boxed.has(key)) {
              boxed.add(key);
              marks.add(this.box(field));
            }
          }
        }
      }

      for (const { field, pi, occupied, fromGapEv, offset, spin } of merged ? [] : orbitals) {
        if (options.display === "probability") {
          // shells use the unsigned amplitude, since probability has no sign
          const amplitudes = field.values.map(Math.abs);
          // by energy both shells take the energy colour (outer one more transparent) instead of the default orange
          const [core, outer] =
            options.colouring === "energy"
              ? [energyColour(occupied, fromGapEv), energyColour(occupied, fromGapEv)]
              : isRole(options.colouring)
                ? [roleColour(options.colouring, offset, spin), roleColour(options.colouring, offset, spin)]
                : [CORE_SHELL, OUTER_SHELL];
          const shells = options.share > 50 ? [{ share: 50, colour: core, opacity: options.opacity }, { share: options.share, colour: outer, opacity: options.opacity * 0.55 }] : [{ share: options.share, colour: core, opacity: options.opacity }];
          for (const shell of shells) {
            const level = amplitudeForShare(field.values, shell.share / 100);
            if (level > 0) {
              const surface = isosurface(amplitudes, field.shape, level);
              marks.add(this.lobe(surface, shell.colour, Math.min(1, shell.opacity)));
              drawn.positive += surface.positions.length / 9;
            }
          }
          if (options.debug) {
            marks.add(this.box(field));
          }
          continue;
        }

        const level = options.levelBy === "share" ? amplitudeForShare(field.values, options.share / 100) : options.isovalue;
        if (!(level > 0)) {
          continue;
        }
        const positive = isosurface(field.values, field.shape, level);
        // the negative lobes are the positive ones of the inverted field
        const negative = isosurface(field.values.map((value) => -value), field.shape, level);
        // by character or energy (or role) both lobes share one colour, since sign is not what is being shown
        const whole =
          options.colouring === "character"
            ? characterColour(pi)
            : options.colouring === "energy"
              ? energyColour(occupied, fromGapEv)
              : isRole(options.colouring)
                ? roleColour(options.colouring, offset, spin)
                : null;
        marks.add(this.lobe(positive, whole ?? POSITIVE_LOBE, options.opacity));
        marks.add(this.lobe(negative, whole ?? NEGATIVE_LOBE, options.opacity));
        drawn.positive += positive.positions.length / 9;
        drawn.negative += negative.positions.length / 9;

        if (options.debug) {
          marks.add(this.box(field));
        }
      }

      content.add(marks);
      this.marks = marks;
    }
    this.stage.requestRender();
    return drawn;
  }

  /**
   * Builds one lobe as a mesh, or as contour lines when drawn as outlines.
   *
   * @param colours RGB per vertex, 0 to 1, or null to use the single colour
   */
  private lobe(surface: Surface, colour: string, opacity: number, colours: Float32Array | null = null): Mesh | LineSegments {
    if (this.outline) {
      const lines = contourLines(surface, OUTLINE_SPACING, colours);
      const geometry = new BufferGeometry();
      geometry.setAttribute("position", new Float32BufferAttribute(lines.positions, 3));
      if (lines.colours) {
        geometry.setAttribute("color", new Float32BufferAttribute(lines.colours, 3));
      }
      // lines never hide what is behind them and are thin, so they are kept stronger than a skin of the same opacity
      const strength = Math.min(1, opacity + 0.25);
      const outline = new LineSegments(geometry, new LineBasicMaterial({ ...(lines.colours ? { vertexColors: true } : { color: colour }), transparent: strength < 1, opacity: strength, depthWrite: false }));
      outline.renderOrder = 3;
      return outline;
    }

    const geometry = new BufferGeometry();
    geometry.setAttribute("position", new Float32BufferAttribute(surface.positions, 3));
    geometry.setAttribute("normal", new Float32BufferAttribute(surface.normals, 3));
    if (colours) {
      geometry.setAttribute("color", new Float32BufferAttribute(colours, 3));
    }
    const mesh = new Mesh(
      geometry,
      // both faces are drawn since the inside of a lobe is seen through its front; a clear surface must not hide what is behind it
      new MeshStandardMaterial({ ...(colours ? { vertexColors: true } : { color: colour }), roughness: 0.4, transparent: opacity < 1, opacity, side: DoubleSide, depthWrite: opacity >= 0.95 }),
    );
    mesh.renderOrder = 3;
    return mesh;
  }

  /** Outlines the field's grid as a box. */
  private box(field: DecodedField): LineSegments {
    const { nx, ny, nz, origin, spacing } = field.shape;
    const [width, height, depth] = [(nx - 1) * spacing, (ny - 1) * spacing, (nz - 1) * spacing];
    const outline = new LineSegments(new EdgesGeometry(new BoxGeometry(width, height, depth)), new LineBasicMaterial({ color: "#888888" }));
    outline.position.set(origin.x + width / 2, origin.y + height / 2, origin.z + depth / 2);
    return outline;
  }
}

/** Disposes the group's mesh and line geometries, which are not shared. */
function disposeGeometry(group: Group): void {
  group.traverse((object) => {
    if (object instanceof Mesh) {
      object.geometry.dispose();
    } else if (object instanceof LineSegments) {
      // grid outlines own their material, which disposing the meshes' materials does not reach
      object.geometry.dispose();
      object.material.dispose();
    }
  });
}
