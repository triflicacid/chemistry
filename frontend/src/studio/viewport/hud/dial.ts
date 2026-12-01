import {Mesh, MeshBasicMaterial, type PerspectiveCamera, Scene, Shape, ShapeGeometry} from "three";

import {ARROW_AT} from "./constants";

/** What a press on the camera HUD takes hold of. */
export type HudHandle = "orbit" | "yaw" | "pitch" | "fly" | "lift" | "fov" | "cone";

/** A point or offset in a dial's own pixels, from its centre, with x to the right and y up. */
export interface HudPoint {
  x: number;
  y: number;
}

/** How a part is drawn. */
export interface Look {
  colour: number;
  opacity: number;
}

export const RESTING: Look = { colour: 0x808080, opacity: 0.35 };
export const HOVERED: Look = { colour: 0x0969da, opacity: 0.8 };
export const ACTIVE: Look = { colour: 0x0969da, opacity: 0.95 };

/** One dial of the camera's controls, drawn in a square of its own. */
export abstract class HudDial {
  /** What the dial is drawn from. */
  readonly scene = new Scene();

  private readonly materials: MeshBasicMaterial[] = [];
  private readonly geometries: { dispose(): void }[] = [];

  /** Brings the dial into line with the camera. */
  update(_camera: PerspectiveCamera): void {}

  /** Sets each part's colour for what is hovered and active. */
  abstract paint(look: (handle: HudHandle) => Look): void;

  /** Frees the dial's resources. */
  dispose(): void {
    this.geometries.forEach((geometry) => geometry.dispose());
    this.materials.forEach((material) => material.dispose());
  }

  protected material(colour = RESTING.colour): MeshBasicMaterial {
    const material = new MeshBasicMaterial({ color: colour, transparent: true, opacity: RESTING.opacity, depthTest: false });
    this.materials.push(material);
    return material;
  }

  /** Registers a geometry to be freed with the rest. */
  protected owned<T extends { dispose(): void }>(geometry: T): T {
    this.geometries.push(geometry);
    return geometry;
  }

  /**
   * Puts outward-pointing arrowheads round a sphere.
   *
   * @param angles in radians, counterclockwise from the right
   * @param at distance from the centre
   */
  protected arrowheads(material: MeshBasicMaterial, angles: number[], at = ARROW_AT): void {
    const head = this.owned(new ShapeGeometry(new Shape().moveTo(0, 7).lineTo(-6, -5).lineTo(6, -5).closePath()));
    for (const angle of angles) {
      const arrow = new Mesh(head, material);
      arrow.position.set(at * Math.cos(angle), at * Math.sin(angle), 0);
      // the tip points along +y unturned, so a quarter turn back points it outward
      arrow.rotation.z = angle - Math.PI / 2;
      arrow.renderOrder = 10;
      this.scene.add(arrow);
    }
  }
}
