import {
  BufferGeometry,
  DoubleSide,
  Float32BufferAttribute,
  Group,
  Mesh,
  MeshStandardMaterial,
  Raycaster,
  type Vector3
} from "three";
import type {Surface} from "../../../render/isosurface";
import type {Stage} from "../../../render/stage";
import type {MoleculeScene} from "./MoleculeScene";

/** One surface of a field, with its colour. */
export interface SurfacePart {
  surface: Surface;
  /** RGB per vertex, 0 to 1, or null to use {@link colour} for the whole surface. */
  colours: Float32Array | null;
  /** Colour used when there are no per-vertex colours. */
  colour: string;
}

/** Surfaces of a scalar field, one for a density or two for positive and negative parts, kept in the molecule's group so they move with it. */
export class FieldSurfaceMesh {
  private marks: Group | null = null;
  private readonly raycaster = new Raycaster();

  constructor(
    private readonly stage: Stage,
    private readonly scene: MoleculeScene,
  ) {}

  /** Drops the reference once the molecule's group has been cleared. */
  forget(): void {
    this.marks = null;
  }

  /** Returns the first surface hit by the pointer's ray, in the molecule's frame, with its distance from the camera, or null on a miss or when nothing is drawn. */
  probe(event: { clientX: number; clientY: number }): { point: Vector3; distance: number } | null {
    if (!this.marks) {
      return null;
    }
    this.raycaster.setFromCamera(this.stage.pointer(event), this.stage.camera);
    const hit = this.raycaster.intersectObjects(this.marks.children, false)[0];
    return hit ? { point: this.scene.content.worldToLocal(hit.point.clone()), distance: hit.distance } : null;
  }

  /** Redraws the surfaces with the given opacity (0 to 1). */
  show(parts: readonly SurfacePart[], opacity: number): void {
    const { content } = this.scene;
    if (this.marks) {
      content.remove(this.marks);
      for (const mesh of this.marks.children as Mesh[]) {
        mesh.geometry.dispose();
        (mesh.material as MeshStandardMaterial).dispose();
      }
      this.marks = null;
    }

    const drawn = parts.filter((part) => part.surface.positions.length > 0);
    if (drawn.length > 0) {
      const marks = new Group();
      for (const { surface, colours, colour } of drawn) {
        const geometry = new BufferGeometry();
        geometry.setAttribute("position", new Float32BufferAttribute(surface.positions, 3));
        geometry.setAttribute("normal", new Float32BufferAttribute(surface.normals, 3));
        if (colours) {
          geometry.setAttribute("color", new Float32BufferAttribute(colours, 3));
        }
        const mesh = new Mesh(
          geometry,
          new MeshStandardMaterial({
            ...(colours ? { vertexColors: true } : { color: colour }),
            roughness: 0.5,
            side: DoubleSide,
            transparent: opacity < 1,
            opacity,
            depthWrite: opacity >= 0.95,
          }),
        );
        mesh.renderOrder = 3;
        marks.add(mesh);
      }
      content.add(marks);
      this.marks = marks;
    }
    this.stage.requestRender();
  }
}
