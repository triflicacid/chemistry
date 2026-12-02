import {
  AmbientLight,
  DirectionalLight,
  PerspectiveCamera,
  PMREMGenerator,
  type Quaternion,
  Scene,
  type Texture,
  Vector2,
  Vector3,
  WebGLRenderer,
} from "three";
import {RoomEnvironment} from "three/examples/jsm/environments/RoomEnvironment.js";
import {OrbitControls} from "three/examples/jsm/controls/OrbitControls.js";
import {UP} from "./primitives";
import {rolled, rollOf} from "./roll";

/** The camera's vertical field of view, in degrees. */
export const FIELD_OF_VIEW = 30;

/** The camera's default azimuth from +z and elevation above level, in degrees, when framing something. */
export const DEFAULT_YAW = 30;
export const DEFAULT_PITCH = 20;

const suppress = (event: Event): void => event.preventDefault();

const AMBIENT_LIGHT = 0.75;
const KEY_LIGHT = 1.1;
const ENVIRONMENT_LIGHT = 0.7;

/** Where a stage is drawn, and what to tell when the view moves. */
export interface StageOptions {
  /** The canvas to draw on; the stage makes its own if absent. */
  canvas?: HTMLCanvasElement;
  /** Whose size the canvas takes. The stage follows it as it changes. */
  sizedBy: Element;
  /** Called after the camera or its orbit point moves. */
  onMove?: () => void;
}

/** A renderer, scene, camera and orbit controls that draw on the next animation frame. */
export class Stage {
  readonly scene = new Scene();
  readonly camera = new PerspectiveCamera(FIELD_OF_VIEW, 1, 0.1, 1000);
  readonly renderer: WebGLRenderer;
  readonly controls: OrbitControls;

  /** The light that reaches everything. */
  private readonly key = new DirectionalLight(0xffffff, KEY_LIGHT);

  /** The light coming from the camera. */
  private readonly ambient = new AmbientLight(0xffffff, AMBIENT_LIGHT);

  private readonly resizer: ResizeObserver;
  private readonly overlays = new Set<(renderer: WebGLRenderer, camera: PerspectiveCamera, capturing: boolean) => void>();
  private pending = 0;
  /** What shiny surfaces reflect. */
  private environment: Texture | null = null;
  /** Where the camera stood when a look-around drag began, while one is under way. */
  private eye: Vector3 | null = null;
  private pressed = -1;

  /** Whether an orbit drag turns the camera in place instead. */
  lookAround = false;

  constructor(private readonly options: StageOptions) {
    this.renderer = new WebGLRenderer({ canvas: options.canvas, antialias: true, alpha: true });
    this.renderer.setPixelRatio(window.devicePixelRatio);

    this.scene.add(this.camera);
    this.scene.add(this.ambient);
    this.key.position.set(0.4, 0.8, 1);
    this.camera.add(this.key);

    this.controls = new OrbitControls(this.camera, this.renderer.domElement);
    this.controls.enableDamping = false;
    // set before the controls hear the event, so they know which button it was
    this.canvas.addEventListener("pointerdown", (event) => (this.pressed = event.button), { capture: true });
    this.controls.addEventListener("start", () => {
      this.eye = this.lookAround && this.pressed === 0 ? this.camera.position.clone() : null;
    });
    this.controls.addEventListener("end", () => (this.eye = null));
    this.controls.addEventListener("change", () => {
      if (this.eye) {
        // the same turn about the camera is looking round
        const forward = this.controls.target.clone().sub(this.camera.position);
        this.camera.position.copy(this.eye);
        this.controls.target.copy(this.eye).add(forward);
      }
      options.onMove?.();
      this.requestRender();
    });

    // right-drag pans, so suppress the context menu
    this.canvas.addEventListener("contextmenu", suppress);

    this.resizer = new ResizeObserver(() => this.resize());
    this.resizer.observe(options.sizedBy);
  }

  /** Lets surfaces reflect a studio-like room. */
  setEnvironment(on: boolean): void {
    if (on && !this.environment) {
      const generator = new PMREMGenerator(this.renderer);
      this.environment = generator.fromScene(new RoomEnvironment(), 0.04).texture;
      generator.dispose();
    }
    this.scene.environment = on ? this.environment : null;
    this.requestRender();
  }

  /** Scales the lighting, where 1 is the usual strength. */
  setBrightness(factor: number): void {
    this.ambient.intensity = AMBIENT_LIGHT * factor;
    this.key.intensity = KEY_LIGHT * factor;
    this.scene.environmentIntensity = ENVIRONMENT_LIGHT * factor;
    this.requestRender();
  }

  /** The canvas the stage draws on. */
  get canvas(): HTMLCanvasElement {
    return this.renderer.domElement;
  }

  /** Frames a sphere from the default angle and orbits its centre. */
  frame(centre: Vector3, radius: number): void {
    const distance = (1.1 * radius) / Math.sin((this.camera.fov * Math.PI) / 360);
    const yaw = (DEFAULT_YAW * Math.PI) / 180;
    const pitch = (DEFAULT_PITCH * Math.PI) / 180;
    this.camera.position.set(
      Math.cos(pitch) * Math.sin(yaw) * distance,
      Math.sin(pitch) * distance,
      Math.cos(pitch) * Math.cos(yaw) * distance,
    ).add(centre);
    this.controls.target.copy(centre);
    this.orient(UP);
    this.controls.update();
    this.options.onMove?.();
    this.requestRender();
  }

  /** How far the camera is rolled from level, in radians, counterclockwise positive. */
  get rolledBy(): number {
    const forward = this.controls.target.clone().sub(this.camera.position);
    return rollOf(new Vector3(0, 1, 0).applyQuaternion(this.camera.quaternion), forward);
  }

  /** Places the camera and its orbit point; `fov` is in degrees and `roll` in radians. */
  place(position: Vector3, target: Vector3, fov: number, roll: number): void {
    this.camera.position.copy(position);
    this.controls.target.copy(target);
    if (fov !== this.camera.fov) {
      this.camera.fov = fov;
      this.camera.updateProjectionMatrix();
    }
    this.orient(UP);
    this.controls.update();
    if (roll !== 0) {
      this.roll(roll);
    }
    this.options.onMove?.();
    this.requestRender();
  }

  /** Moves the orbit point and the camera with it. */
  pivotOn(to: Vector3): void {
    this.camera.position.add(to.clone().sub(this.controls.target));
    this.controls.target.copy(to);
    this.controls.update();
    this.options.onMove?.();
    this.requestRender();
  }

  /** Looks at the orbit point from direction `from`, keeping the distance. */
  lookFrom(from: Vector3): void {
    // looking along an axis asks for that exact view, not a tilted one
    this.orient(UP);
    const distance = this.camera.position.distanceTo(this.controls.target);
    this.camera.position.copy(this.controls.target).addScaledVector(from.clone().normalize(), distance);
    this.controls.update();
    this.options.onMove?.();
    this.requestRender();
  }

  /** Rolls the camera about its view direction; positive radians turn the picture counterclockwise. */
  roll(angle: number): void {
    const forward = this.controls.target.clone().sub(this.camera.position);
    const screenUp = new Vector3(0, 1, 0).applyQuaternion(this.camera.quaternion);
    this.orient(rolled(screenUp, forward, angle));
    this.controls.update();
    this.options.onMove?.();
    this.requestRender();
  }

  /** Removes the roll so the screen's up is the scene's up again. */
  level(): void {
    this.orient(UP);
    this.controls.update();
    this.options.onMove?.();
    this.requestRender();
  }

  /** Sets the camera's up unit vector and tells the controls, which read it only at construction. */
  private orient(up: Vector3): void {
    this.camera.up.copy(up);
    const held = this.controls as unknown as { _quat: Quaternion; _quatInverse: Quaternion };
    held._quat.setFromUnitVectors(up, new Vector3(0, 1, 0));
    held._quatInverse.copy(held._quat).invert();
  }

  /** Converts a pointer event to device coordinates on the canvas, -1 to 1 with y up. */
  pointer(event: { clientX: number; clientY: number }): Vector2 {
    const box = this.canvas.getBoundingClientRect();
    return new Vector2(((event.clientX - box.left) / box.width) * 2 - 1, -((event.clientY - box.top) / box.height) * 2 + 1);
  }

  /** Schedules a draw on the next animation frame unless one is waiting. */
  requestRender(): void {
    if (this.pending === 0) {
      this.pending = requestAnimationFrame(() => {
        this.pending = 0;
        this.render();
      });
    }
  }

  /** Adds an overlay drawn after the scene and returns a function that removes it. */
  addOverlay(draw: (renderer: WebGLRenderer, camera: PerspectiveCamera, capturing: boolean) => void): () => void {
    this.overlays.add(draw);
    return () => this.overlays.delete(draw);
  }

  /** Draws the scene and its overlays now; `capturing` is true when saving a picture. */
  render(capturing = false): void {
    this.renderer.render(this.scene, this.camera);
    this.overlays.forEach((draw) => draw(this.renderer, this.camera, capturing));
  }

  /** Draws now and returns the canvas as a PNG data URL, transparent where nothing is drawn. */
  capture(): string {
    // the buffer is cleared after the page shows it, so read it in the same task
    this.render(true);
    return this.renderer.domElement.toDataURL("image/png");
  }

  /** Stops resizing and drawing and releases the renderer and controls. */
  dispose(): void {
    cancelAnimationFrame(this.pending);
    this.pending = 0;
    this.resizer.disconnect();
    this.canvas.removeEventListener("contextmenu", suppress);
    this.controls.dispose();
    this.environment?.dispose();
    this.renderer.dispose();
  }

  private resize(): void {
    const width = Math.max(1, this.options.sizedBy.clientWidth);
    const height = Math.max(1, this.options.sizedBy.clientHeight);
    this.renderer.setSize(width, height, false);
    this.camera.aspect = width / height;
    this.camera.updateProjectionMatrix();
    this.requestRender();
  }
}
