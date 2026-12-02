import { ArrowHelper, type LineBasicMaterial, type Material, type Mesh, PerspectiveCamera, Scene, Vector2, Vector3, type WebGLRenderer } from "three";
import type { LabelFactory } from "../../../render/labels";

/** The axes' colours, matching the scene's axes. */
const COLOURS = ["#e41a1c", "#2ca02c", "#1f4fd8"];

const NAMES = ["X", "Y", "Z"];

/** Distance of the camera from the centre, in axis drawing units. */
const DISTANCE = 6;

/** Pixels within which a click picks an axis's end. */
const REACH = 18;

/** Where each axis's letter sits and a click picks it. */
const TIPS = [new Vector3(1.45, 0, 0), new Vector3(0, 1.45, 0), new Vector3(0, 0, 1.45)];

/** A small set of labelled axes drawn in a corner of the canvas. */
export class Triad {
  private readonly scene = new Scene();
  private readonly camera = new PerspectiveCamera(40, 1, 0.1, 50);

  /** Whether to draw it. */
  visible = false;

  /** `size` and `margin` (from the canvas's lower left corner) are in CSS pixels. */
  constructor(
    labels: LabelFactory,
    private readonly size = 110,
    private readonly margin = 12,
  ) {
    [new Vector3(1, 0, 0), new Vector3(0, 1, 0), new Vector3(0, 0, 1)].forEach((direction, i) => {
      const arrow = new ArrowHelper(direction, new Vector3(), 1, COLOURS[i], 0.3, 0.2);
      this.scene.add(arrow);

      const label = labels.label(NAMES[i] as string, COLOURS[i] as string, 0.5);
      label.position.copy(direction).multiplyScalar(1.45);
      this.scene.add(label);
    });
  }

  /** The direction of the axis letter clicked, or null if none or the triad is hidden. */
  axisAt(canvas: DOMRect, x: number, y: number): Vector3 | null {
    if (!this.visible) {
      return null;
    }

    // pixels within the triad's square, from its lower left corner like its viewport
    const px = x - canvas.left - this.margin;
    const py = canvas.bottom - y - this.margin;
    if (px < 0 || py < 0 || px > this.size || py > this.size) {
      return null;
    }

    let nearest: Vector3 | null = null;
    let best = REACH;
    for (const tip of TIPS) {
      const ndc = tip.clone().project(this.camera);
      const distance = Math.hypot(((ndc.x + 1) / 2) * this.size - px, ((ndc.y + 1) / 2) * this.size - py);
      if (distance < best) {
        best = distance;
        nearest = tip.clone().normalize();
      }
    }
    return nearest;
  }

  /** Draws the triad over the scene, turned as `from` is. */
  draw(renderer: WebGLRenderer, from: PerspectiveCamera): void {
    if (!this.visible) {
      return;
    }

    this.camera.quaternion.copy(from.quaternion);
    this.camera.position.set(0, 0, DISTANCE).applyQuaternion(from.quaternion);

    const whole = renderer.getSize(new Vector2());
    const clears = renderer.autoClear;

    // drawn over the scene regardless of what is in front of it
    renderer.autoClear = false;
    renderer.setScissorTest(true);
    renderer.setViewport(this.margin, this.margin, this.size, this.size);
    renderer.setScissor(this.margin, this.margin, this.size, this.size);
    renderer.clearDepth();
    renderer.render(this.scene, this.camera);

    renderer.setScissorTest(false);
    renderer.setViewport(0, 0, whole.x, whole.y);
    renderer.autoClear = clears;
  }

  /** Frees the materials, but not the letters' textures. */
  dispose(): void {
    this.scene.traverse((object) => {
      const material = (object as Mesh).material as Material | Material[] | undefined;
      [material ?? []].flat().forEach((each) => (each as LineBasicMaterial).dispose());
    });
  }
}
