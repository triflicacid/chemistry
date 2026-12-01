import type {CameraLock} from "../camera/CameraLock";
import type {InteractionHandler} from "./PointerRouter";

/**
 * Keeps the camera still while a molecule or bond handle is under the pointer; the handles are transform controls that hear the press themselves, so this does not swallow it.
 */
export class TransformHandleInteraction implements InteractionHandler {
  readonly swallows = false;

  /** @param lock must be held before the camera's own controls hear the press */
  constructor(
    private readonly lock: CameraLock,
    private readonly hovered: () => boolean,
  ) {}

  hitTest(): boolean {
    return this.hovered();
  }

  press(event: PointerEvent): boolean {
    if (event.button !== 0 || !this.hovered()) {
      return false;
    }

    // the handle takes hold of the press, and the camera must stay put
    this.lock.hold("transformHandle");
    return true;
  }

  // the handles lock the camera themselves once they hold the press; this hold only has to come first
  release(): void {
    this.lock.release("transformHandle");
  }

  cancel(): void {
    this.lock.release("transformHandle");
  }
}
