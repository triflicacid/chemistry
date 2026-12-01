import {
  Mesh,
  MeshBasicMaterial,
  OrthographicCamera,
  RingGeometry,
  Scene,
  Shape,
  ShapeGeometry,
  Vector2,
  type WebGLRenderer,
} from "three";

/** The ring's radius, in CSS pixels. */
export const ROLL_RING_RADIUS = 62;

/** How far either side of the ring a press still grabs it, in CSS pixels. */
export const ROLL_RING_REACH = 11;

/** Extent of the drawing square past the ring, in CSS pixels. */
const MARGIN = 14;

const RESTING = { colour: 0x808080, opacity: 0.35 };
const HOVERED = { colour: 0x0969da, opacity: 0.8 };
const ACTIVE = { colour: 0x0969da, opacity: 0.95 };

/**
 * Whether a point is within reach of the ring.
 *
 * @param dx right of the ring's centre, in pixels
 * @param dy above the ring's centre, in pixels
 */
export function onRing(dx: number, dy: number): boolean {
  return Math.abs(Math.hypot(dx, dy) - ROLL_RING_RADIUS) <= ROLL_RING_REACH;
}

/** The angle of a point round the ring, in radians counterclockwise from the right, as the screen shows it. */
export function angleAround(dx: number, dy: number): number {
  return Math.atan2(dy, dx);
}

/** A faint ring with an arrowhead each way round, drawn in the lower left corner of the canvas. */
export class RollRing {
  /** Whether the pointer is over it, which brightens it. */
  hovered = false;

  /** Whether it is being turned, which brightens it further. */
  active = false;

  private readonly scene = new Scene();
  private readonly camera: OrthographicCamera;
  private readonly material = new MeshBasicMaterial({ color: RESTING.colour, transparent: true, opacity: RESTING.opacity, depthTest: false });
  private readonly meshes: Mesh[] = [];
  private readonly half = ROLL_RING_RADIUS + MARGIN;

  /** @param centre distance of the ring's centre from the canvas's left and bottom edges, in CSS pixels; at least {@link ROLL_RING_RADIUS} plus the margin so the ring fits */
  constructor(private readonly centre: number) {
    this.camera = new OrthographicCamera(-this.half, this.half, this.half, -this.half, -1, 1);

    const ring = new Mesh(new RingGeometry(ROLL_RING_RADIUS - 1.5, ROLL_RING_RADIUS + 1.5, 96), this.material);
    this.scene.add(ring);
    this.meshes.push(ring);

    // arrowheads either side of the top, pointing away from it, one each way round
    const head = new Shape().moveTo(0, 7).lineTo(-6, -5).lineTo(6, -5).closePath();
    [
      { at: (125 * Math.PI) / 180, turn: 0 },
      { at: (55 * Math.PI) / 180, turn: Math.PI },
    ].forEach(({ at, turn }) => {
      const arrow = new Mesh(new ShapeGeometry(head), this.material);
      arrow.position.set(ROLL_RING_RADIUS * Math.cos(at), ROLL_RING_RADIUS * Math.sin(at), 0);
      // the tip points along the ring, at a right angle to the radius at `at`
      arrow.rotation.z = at + turn;
      this.scene.add(arrow);
      this.meshes.push(arrow);
    });
  }

  /** The pointer's offset right of and above the ring's centre, in pixels. */
  offsetOf(canvas: DOMRect, x: number, y: number): { dx: number; dy: number } {
    return { dx: x - (canvas.left + this.centre), dy: canvas.bottom - this.centre - y };
  }

  /** Whether the pointer is on the ring. */
  hit(canvas: DOMRect, x: number, y: number): boolean {
    const { dx, dy } = this.offsetOf(canvas, x, y);
    return onRing(dx, dy);
  }

  /** The pointer's angle round the ring, in radians counterclockwise from the right. */
  angleAt(canvas: DOMRect, x: number, y: number): number {
    const { dx, dy } = this.offsetOf(canvas, x, y);
    return angleAround(dx, dy);
  }

  /** Draws the ring over what the renderer has already drawn. */
  draw(renderer: WebGLRenderer): void {
    const look = this.active ? ACTIVE : this.hovered ? HOVERED : RESTING;
    this.material.color.setHex(look.colour);
    this.material.opacity = look.opacity;

    const side = this.half * 2;
    const left = this.centre - this.half;
    const whole = renderer.getSize(new Vector2());
    const clears = renderer.autoClear;

    renderer.autoClear = false;
    renderer.setScissorTest(true);
    renderer.setViewport(left, left, side, side);
    renderer.setScissor(left, left, side, side);
    renderer.render(this.scene, this.camera);

    renderer.setScissorTest(false);
    renderer.setViewport(0, 0, whole.x, whole.y);
    renderer.autoClear = clears;
  }

  /** Frees the ring's resources. */
  dispose(): void {
    this.meshes.forEach((mesh) => mesh.geometry.dispose());
    this.material.dispose();
  }
}
