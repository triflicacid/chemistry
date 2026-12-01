import type {Stage} from "../../../render/stage";
import {sweep} from "../../../render/roll";
import type {RollRing} from "../hud/rollRing";
import type {CameraLock} from "../camera/CameraLock";
import {DOUBLE_CLICK_MS} from "./constants";
import type {InteractionHandler} from "./PointerRouter";

/** The dial round the triad. */
export class RollRingInteraction implements InteractionHandler {
  readonly swallows = true;

  /** The pointer's last angle round the ring, in radians; null while not turning. */
  private rolling: { last: number } | null = null;
  /** When the ring was last pressed, in performance.now milliseconds. */
  private lastPress = 0;

  constructor(
    private readonly stage: Stage,
    private readonly ring: RollRing,
    private readonly lock: CameraLock,
    private readonly resting: () => string,
  ) {}

  hitTest(event: PointerEvent): boolean {
    return this.ring.hit(this.stage.canvas.getBoundingClientRect(), event.clientX, event.clientY);
  }

  press(event: PointerEvent): boolean {
    const box = this.stage.canvas.getBoundingClientRect();
    if (event.button !== 0 || !this.ring.hit(box, event.clientX, event.clientY)) {
      return false;
    }

    const now = performance.now();
    if (now - this.lastPress < DOUBLE_CLICK_MS) {
      this.lastPress = 0;
      this.stage.level();
      return true;
    }
    this.lastPress = now;

    this.lock.hold("rollRing");
    this.stage.canvas.setPointerCapture(event.pointerId);
    this.stage.canvas.style.cursor = "grabbing";
    this.rolling = { last: this.ring.angleAt(box, event.clientX, event.clientY) };
    this.ring.active = true;
    this.stage.requestRender();
    return true;
  }

  move(event: PointerEvent): void {
    const rolling = this.rolling;
    if (rolling) {
      // rolls by the pointer's sweep round the ring since the last move, however far from it
      const angle = this.ring.angleAt(this.stage.canvas.getBoundingClientRect(), event.clientX, event.clientY);
      this.stage.roll(sweep(rolling.last, angle));
      rolling.last = angle;
    }
  }

  release(): void {
    this.endRoll();
  }

  cancel(): void {
    this.endRoll();
  }

  hover(_event: PointerEvent, over: boolean): void {
    if (over !== this.ring.hovered) {
      this.ring.hovered = over;
      this.stage.requestRender();
    }
  }

  cursor(): string {
    return "grab";
  }

  leave(): void {
    if (this.ring.hovered) {
      this.ring.hovered = false;
      this.stage.requestRender();
    }
  }

  private endRoll(): void {
    if (!this.rolling) {
      return;
    }
    this.rolling = null;
    this.ring.active = false;
    this.lock.release("rollRing");
    this.stage.canvas.style.cursor = this.resting();
    this.stage.requestRender();
  }
}
