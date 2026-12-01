import { useEffect, useRef } from "react";
import { type Binding, dispatchKey } from "./binding";

/** Listens for shortcuts on the window while the component is mounted; leave out a binding that is not wanted at the moment. */
export function useHotkeys(bindings: readonly Binding[]): void {
  const latest = useRef(bindings);
  latest.current = bindings;

  useEffect(() => {
    const onCapture = (event: KeyboardEvent) => dispatchKey(latest.current, event, true);
    const onBubble = (event: KeyboardEvent) => dispatchKey(latest.current, event, false);
    window.addEventListener("keydown", onCapture, { capture: true });
    window.addEventListener("keydown", onBubble);
    return () => {
      window.removeEventListener("keydown", onCapture, { capture: true });
      window.removeEventListener("keydown", onBubble);
    };
  }, []);
}
