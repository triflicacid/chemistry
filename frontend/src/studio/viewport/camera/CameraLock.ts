import type {Stage} from "../../../render/stage";

/** What may be keeping the camera's controls from answering the pointer. */
export type CameraHolder = "cameraHud" | "rollRing" | "transformHandle" | "moleculeHandles" | "bondHandles" | "atomDrag" | "ringAim" | "marquee";

/** Keeps the camera's controls off while anything else has hold of the pointer. */
export class CameraLock {
  private readonly holders = new Set<CameraHolder>();

  constructor(private readonly stage: Stage) {}

  /** Keeps the camera still on behalf of `holder`. */
  hold(holder: CameraHolder): void {
    this.holders.add(holder);
    this.apply();
  }

  /** Lets go of the camera on behalf of `holder`. */
  release(holder: CameraHolder): void {
    this.holders.delete(holder);
    this.apply();
  }

  private apply(): void {
    this.stage.controls.enabled = this.holders.size === 0;
  }
}
