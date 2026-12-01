/** Asks the viewport to bring atoms into view. */
export class FocusModel {
  private readonly listeners = new Set<(atoms: readonly string[]) => void>();

  /** Listens for requests; returns the function that unsubscribes. */
  readonly subscribe = (listener: (atoms: readonly string[]) => void): (() => void) => {
    this.listeners.add(listener);
    return () => this.listeners.delete(listener);
  };

  /** Asks for the camera to centre on atoms. */
  focus(atoms: readonly string[]): void {
    this.listeners.forEach((listener) => listener(atoms));
  }
}
