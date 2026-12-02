import {Observable} from "./observable";

/** Whether debug mode is on. */
export class DebugModel extends Observable<boolean> {
  constructor() {
    super(false);
  }

  to(on: boolean): void {
    if (this.get() !== on) {
      this.set(on);
    }
  }
}
