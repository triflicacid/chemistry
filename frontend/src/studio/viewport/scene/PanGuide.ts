import {
  ArrowHelper,
  BufferGeometry,
  CanvasTexture,
  CircleGeometry,
  DoubleSide,
  Float32BufferAttribute,
  Group,
  Line,
  LineBasicMaterial,
  LineSegments,
  Mesh,
  MeshBasicMaterial,
  Sprite,
  SpriteMaterial,
  Vector3,
} from "three";
import type {Stage} from "../../../render/stage";

const COLOUR = 0x1f9d8b;

/** Guide size as a fraction of the camera's distance to its target. */
const SCALE = 0.25;

/** Label height as a fraction of the camera's distance to its target. */
const LABEL_HEIGHT = 0.04;

const LABEL_WIDTH_PX = 512;
const LABEL_HEIGHT_PX = 80;

/** Debug overlay shown while the view is panned: orbit-point cross, drag plane and a trail with its length. */
export class PanGuide {
  private readonly root = new Group();
  /** The cross at the orbit point, shown whenever the guide is. */
  private readonly pivot = new Group();
  /** The plane and its arrows, facing the camera and shown only during a pan drag. */
  private readonly plane = new Group();
  private readonly trail = new Line(new BufferGeometry(), new LineBasicMaterial({ color: COLOUR, depthTest: false }));
  private readonly canvas = document.createElement("canvas");
  private readonly texture = new CanvasTexture(this.canvas);
  private readonly label = new Sprite(new SpriteMaterial({ map: this.texture, depthTest: false, transparent: true }));

  private enabled = false;
  /** Orbit point at drag start, or null when not dragging. */
  private from: Vector3 | null = null;

  constructor(private readonly stage: Stage) {
    this.canvas.width = LABEL_WIDTH_PX;
    this.canvas.height = LABEL_HEIGHT_PX;
    this.label.scale.set((LABEL_WIDTH_PX / LABEL_HEIGHT_PX) * LABEL_HEIGHT, LABEL_HEIGHT, 1);
    this.label.renderOrder = 10;
    this.trail.renderOrder = 10;
    this.trail.frustumCulled = false;

    const reach = 0.12;
    const cross = new LineSegments(
      new BufferGeometry().setAttribute(
        "position",
        new Float32BufferAttribute([-reach, 0, 0, reach, 0, 0, 0, -reach, 0, 0, reach, 0, 0, 0, -reach, 0, 0, reach], 3),
      ),
      new LineBasicMaterial({ color: COLOUR, depthTest: false }),
    );
    cross.renderOrder = 10;
    this.pivot.add(cross);

    const disc = new Mesh(new CircleGeometry(1, 48), new MeshBasicMaterial({ color: COLOUR, transparent: true, opacity: 0.1, depthTest: false, side: DoubleSide }));
    disc.renderOrder = 9;
    this.plane.add(disc, this.arrow(new Vector3(1, 0, 0)), this.arrow(new Vector3(0, 1, 0)));

    this.root.visible = false;
    this.plane.visible = false;
    this.trail.visible = false;
    this.label.visible = false;
    this.root.add(this.pivot, this.plane);
    // the trail and label use scene units, so they are not scaled with the root
    stage.scene.add(this.root, this.trail, this.label);
  }

  /** Shows or hides the guide; wanted is true when debugging is on and the view is being panned. */
  show(wanted: boolean): void {
    this.enabled = wanted;
    if (!wanted) {
      this.from = null;
    }
    this.update();
  }

  /** Starts a drag from the current orbit point. */
  begin(): void {
    this.from = this.stage.controls.target.clone();
    this.update();
  }

  /** Ends the drag, removing the plane and trail. */
  end(): void {
    this.from = null;
    this.update();
  }

  /** Moves the guide to the orbit point and redraws the trail from the drag start. */
  update(): void {
    const { camera, controls } = this.stage;
    const dragging = this.enabled && this.from !== null;
    this.root.visible = this.enabled;
    this.plane.visible = dragging;
    this.trail.visible = dragging;
    this.label.visible = dragging;

    if (this.enabled) {
      const target = controls.target;
      const scale = camera.position.distanceTo(target) * SCALE;
      this.root.position.copy(target);
      this.root.scale.setScalar(scale);
      this.plane.quaternion.copy(camera.quaternion);

      if (this.from) {
        const delta = target.clone().sub(this.from);
        this.trail.geometry.setFromPoints([this.from, target]);
        this.paint(delta);
        this.label.position.copy(this.from).add(target).multiplyScalar(0.5);
        const height = (scale / SCALE) * LABEL_HEIGHT;
        this.label.scale.set((LABEL_WIDTH_PX / LABEL_HEIGHT_PX) * height, height, 1);
      }
    }
    this.stage.requestRender();
  }

  /** Releases the guide's geometry, materials and texture. */
  dispose(): void {
    this.stage.scene.remove(this.root, this.trail, this.label);
    this.root.traverse((object) => {
      if (object instanceof Mesh || object instanceof LineSegments || object instanceof Line) {
        object.geometry.dispose();
        (object.material as LineBasicMaterial).dispose();
      }
    });
    this.trail.geometry.dispose();
    (this.trail.material as LineBasicMaterial).dispose();
    this.texture.dispose();
    this.label.material.dispose();
  }

  /** An arrow from the plane's centre along the given axis. */
  private arrow(direction: Vector3): ArrowHelper {
    const arrow = new ArrowHelper(direction, new Vector3(), 0.9, COLOUR, 0.2, 0.12);
    for (const part of [arrow.line, arrow.cone]) {
      part.renderOrder = 10;
      (part.material as LineBasicMaterial | MeshBasicMaterial).depthTest = false;
    }
    return arrow;
  }

  /** Writes the pan distance and its components on the label. */
  private paint(delta: Vector3): void {
    const context = this.canvas.getContext("2d") as CanvasRenderingContext2D;
    const text = `Δ ${delta.length().toFixed(2)} Å  (${[delta.x, delta.y, delta.z].map((n) => n.toFixed(2)).join(", ")})`;
    context.clearRect(0, 0, LABEL_WIDTH_PX, LABEL_HEIGHT_PX);
    context.font = "bold 40px sans-serif";
    context.textAlign = "center";
    context.textBaseline = "middle";
    context.lineWidth = 8;
    context.lineJoin = "round";
    context.strokeStyle = "#ffffff";
    context.strokeText(text, LABEL_WIDTH_PX / 2, LABEL_HEIGHT_PX / 2);
    context.fillStyle = "#117a6b";
    context.fillText(text, LABEL_WIDTH_PX / 2, LABEL_HEIGHT_PX / 2);
    this.texture.needsUpdate = true;
  }
}
