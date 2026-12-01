import {
  BufferGeometry,
  CanvasTexture,
  DoubleSide,
  Float32BufferAttribute,
  LinearFilter,
  Mesh,
  MeshBasicMaterial,
  Raycaster,
  SRGBColorSpace,
  type Vector3
} from "three";
import type {Stage} from "../../../render/stage";
import type {SliceDrawing} from "../../layout/slice";
import type {MoleculeScene} from "./MoleculeScene";

/** Picture pixels per sample, so contour lines are drawn finer than the samples. */
const SCALE = 3;

/** Contour line colour, chosen to show on both the light and deep ends of the scales. */
const CONTOUR_COLOUR = "rgba(20, 20, 20, 0.55)";

/** Plane opacity (0 to 1), low enough to see atoms behind it. */
const OPACITY = 0.92;

/** A field drawn on a plane through the molecule as a colour picture with contour lines. */
export class SlicePlane {
  private mesh: Mesh | null = null;
  private readonly raycaster = new Raycaster();

  constructor(
    private readonly stage: Stage,
    private readonly scene: MoleculeScene,
  ) {}

  /** Drops the reference once the molecule's group has been cleared. */
  forget(): void {
    this.mesh = null;
  }

  /** Returns where the pointer's ray meets the plane, in the molecule's frame, with its distance from the camera, or null if there is no plane or it is missed. */
  probe(event: { clientX: number; clientY: number }): { point: Vector3; distance: number } | null {
    if (!this.mesh) {
      return null;
    }
    this.raycaster.setFromCamera(this.stage.pointer(event), this.stage.camera);
    const hit = this.raycaster.intersectObject(this.mesh, false)[0];
    return hit ? { point: this.scene.content.worldToLocal(hit.point.clone()), distance: hit.distance } : null;
  }

  /** Redraws the plane; null draws none. */
  show(drawing: SliceDrawing | null): void {
    const { content } = this.scene;
    if (this.mesh) {
      content.remove(this.mesh);
      this.mesh.geometry.dispose();
      const material = this.mesh.material as MeshBasicMaterial;
      material.map?.dispose();
      material.dispose();
      this.mesh = null;
    }

    if (drawing) {
      const texture = new CanvasTexture(this.picture(drawing));
      texture.colorSpace = SRGBColorSpace;
      texture.minFilter = LinearFilter;
      texture.magFilter = LinearFilter;
      // picture row 0 is the low end of the second axis, matching the plane's first corners
      texture.flipY = false;

      const geometry = new BufferGeometry();
      geometry.setAttribute("position", new Float32BufferAttribute(drawing.corners.flatMap(({ x, y, z }) => [x, y, z]), 3));
      // a sample sits at its pixel's centre, so the plane edges are half a pixel in from the picture edges
      const [u0, v0, u1, v1] = [0.5 / drawing.width, 0.5 / drawing.height, 1 - 0.5 / drawing.width, 1 - 0.5 / drawing.height];
      geometry.setAttribute("uv", new Float32BufferAttribute([u0, v0, u1, v0, u1, v1, u0, v1], 2));
      geometry.setIndex([0, 1, 2, 0, 2, 3]);

      const mesh = new Mesh(geometry, new MeshBasicMaterial({ map: texture, transparent: true, opacity: OPACITY, side: DoubleSide, depthWrite: false, toneMapped: false }));
      mesh.renderOrder = 2;
      content.add(mesh);
      this.mesh = mesh;
    }
    this.stage.requestRender();
  }

  /** Returns a canvas with the smoothed samples and the contour lines over them. */
  private picture({ pixels, width, height, contours }: SliceDrawing): HTMLCanvasElement {
    const samples = document.createElement("canvas");
    samples.width = width;
    samples.height = height;
    samples.getContext("2d")?.putImageData(new ImageData(new Uint8ClampedArray(pixels), width, height), 0, 0);

    const canvas = document.createElement("canvas");
    canvas.width = width * SCALE;
    canvas.height = height * SCALE;
    const context = canvas.getContext("2d");
    if (!context) {
      return canvas;
    }

    context.imageSmoothingEnabled = true;
    context.imageSmoothingQuality = "high";
    context.drawImage(samples, 0, 0, canvas.width, canvas.height);

    context.strokeStyle = CONTOUR_COLOUR;
    context.lineWidth = 1;
    context.beginPath();
    // line ends are placed at sample centres
    const place = (sample: number) => (sample + 0.5) * SCALE;
    for (let at = 0; at + 3 < contours.length; at += 4) {
      context.moveTo(place(contours[at] as number), place(contours[at + 1] as number));
      context.lineTo(place(contours[at + 2] as number), place(contours[at + 3] as number));
    }
    context.stroke();
    return canvas;
  }
}
