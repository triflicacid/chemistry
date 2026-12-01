import {OrthographicCamera, type PerspectiveCamera, type Scene, Vector2, type WebGLRenderer} from "three";

import {HUD_GAP, HUD_MARGIN, HUD_SIZE} from "./constants";
import {FovDial, fovOfSliderOffset} from "./fovDial";
import {FlyDial} from "./flyDial";
import {OrbitDial} from "./orbitDial";
import {ACTIVE, type HudHandle, type HudPoint, HOVERED, type Look, RESTING} from "./dial";

/** Three camera dials in the lower right corner, drawn like the triad: a fly stick, a field-of-view cone and an orbit sphere (rightmost), in a row. */
export class CameraHud {
  /** Whether to draw the dials and take presses. */
  visible = false;

  /** The part under the pointer, which is brightened. */
  hovered: HudHandle | null = null;

  /** The part being dragged, which is brightened further. */
  active: HudHandle | null = null;

  private readonly camera = new OrthographicCamera(-HUD_SIZE / 2, HUD_SIZE / 2, HUD_SIZE / 2, -HUD_SIZE / 2, -200, 200);
  private readonly orbit = new OrbitDial();
 private readonly fly = new FlyDial();
  private readonly fov = new FovDial();

  /** The fly stick's ball offset from its centre, in pixels with y up. */
  get stick(): HudPoint {
    return this.fly.ball;
  }

  set stick(point: HudPoint) {
    this.fly.ball = point;
  }

  /** The fly stick's lift ring turn, from -1 to 1 with rising positive. */
  get lift(): number {
    return this.fly.lift;
  }

  set lift(amount: number) {
    this.fly.lift = amount;
  }

  /**
   * The angle of a pointer round the fly stick, which turns its lift ring.
   *
   * @param canvas the canvas's box on the page
   * @param x pointer x on the page
   * @param y pointer y on the page
   * @returns radians, counterclockwise from the right
   */
  flyAngleAt(canvas: DOMRect, x: number, y: number): number {
    const offset = this.offsetFrom(canvas, x, y, this.flyCentre(canvas.width));
    return Math.atan2(offset.y, offset.x);
  }

  /**
   * The field of view a pointer on the slider asks for.
   *
   * @param canvas the canvas's box on the page
   * @param x pointer x on the page
   * @returns degrees; the end's if the pointer is beyond the track
   */
  fovAt(canvas: DOMRect, x: number): number {
    return fovOfSliderOffset(x - canvas.left - this.fovCentre(canvas.width));
  }

  /**
   * The field of view, in degrees, a pointer asks for by pulling the cone.
   *
   * @param canvas the canvas's box on the page
   * @param x pointer x on the page
   * @param y pointer y on the page
   */
  fovOfCone(canvas: DOMRect, x: number, y: number): number {
    return this.fov.fovOfCone(this.offsetFrom(canvas, x, y, this.fovCentre(canvas.width)));
  }

  /**
   * The part under the pointer; null if the dials are hidden or the pointer is over none.
   *
   * @param canvas the canvas's box on the page
   * @param x pointer x on the page
   * @param y pointer y on the page
   */
  hit(canvas: DOMRect, x: number, y: number): HudHandle | null {
    if (!this.visible) {
      return null;
    }
    const orbit = this.offsetFrom(canvas, x, y, this.orbitCentre(canvas.width));
   const fly = this.offsetFrom(canvas, x, y, this.flyCentre(canvas.width));
    const fov = this.offsetFrom(canvas, x, y, this.fovCentre(canvas.width));
    return this.orbit.hit(orbit.x, orbit.y) ?? this.fly.hit(fly.x, fly.y) ?? this.fov.hit(fov.x, fov.y);
  }

  /** The distance between the dials' centres. */
  private get spacing(): number {
    return HUD_SIZE + HUD_GAP;
  }

  private orbitCentre(width: number): number {
    return width - HUD_MARGIN - HUD_SIZE / 2;
  }

  private flyCentre(width: number): number {
    return this.orbitCentre(width) - this.spacing;
  }

  private fovCentre(width: number): number {
    return this.flyCentre(width) - this.spacing;
  }

  private offsetFrom(canvas: DOMRect, x: number, y: number, centreX: number): HudPoint {
    return { x: x - canvas.left - centreX, y: canvas.bottom - HUD_MARGIN - HUD_SIZE / 2 - y };
  }

  private look = (handle: HudHandle): Look =>
    this.active === handle ? ACTIVE : this.hovered === handle && this.active === null ? HOVERED : RESTING;

  /**
   * Draws the dials over what the renderer has already drawn.
   *
   * @param from the camera the scene was drawn with; the orbit sphere takes its orientation and the cone its field of view
   */
  draw(renderer: WebGLRenderer, from: PerspectiveCamera): void {
    if (!this.visible) {
      return;
    }

    [this.orbit, this.fly, this.fov].forEach((widget) => {
      widget.update(from);
      widget.paint(this.look);
    });

    const whole = renderer.getSize(new Vector2());
    const clears = renderer.autoClear;
    renderer.autoClear = false;
    renderer.setScissorTest(true);
    this.render(renderer, this.orbit.scene, this.orbitCentre(whole.x) - HUD_SIZE / 2);
   this.render(renderer, this.fly.scene, this.flyCentre(whole.x) - HUD_SIZE / 2);
    this.render(renderer, this.fov.scene, this.fovCentre(whole.x) - HUD_SIZE / 2);
    renderer.setScissorTest(false);
    renderer.setViewport(0, 0, whole.x, whole.y);
    renderer.autoClear = clears;
  }

  private render(renderer: WebGLRenderer, scene: Scene, left: number): void {
    renderer.setViewport(left, HUD_MARGIN, HUD_SIZE, HUD_SIZE);
    renderer.setScissor(left, HUD_MARGIN, HUD_SIZE, HUD_SIZE);
    renderer.clearDepth();
    renderer.render(scene, this.camera);
  }

  /** Frees the dials' resources. */
  dispose(): void {
    [this.orbit, this.fly, this.fov].forEach((widget) => widget.dispose());
  }
}
