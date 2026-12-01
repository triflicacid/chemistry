import {useCallback, useEffect, useRef} from "react";

/**
 * Says that something cannot be done. A result warns every time, except an automatic one (asked only because the session changed) that repeats the previous reason.
 *
 * @returns a function to tell each result to: the reason it was not done, or null if it was; and whether it answers an automatic request
 */
export function useWarner(warn: (message: string) => void): (reason: string | null, automatic?: boolean) => void {
  const last = useRef<string | null>(null);
  return useCallback(
    (reason: string | null, automatic = false) => {
      if (reason !== null && !(automatic && reason === last.current)) {
        warn(reason);
      }
      last.current = reason;
    },
    [warn],
  );
}

/**
 * Asks for something whenever it is wanted and the session changes, flagging asks made only because the session changed as automatic.
 *
 * @param settings what it is of, as a string that differs whenever that does
 * @param ask asks for it, told whether the ask is automatic
 * @param again what else makes it be asked for again, as a string; that counts as automatic, as when a slice plane is slid along
 */
export function useAsk(wanted: boolean, settings: string, version: number | undefined, ask: (automatic: boolean) => void, again = ""): void {
  const before = useRef<string | null>(null);
  const latest = useRef(ask);
  latest.current = ask;

  useEffect(() => {
    if (!wanted) {
      before.current = null;
      return;
    }
    const automatic = before.current === settings;
    before.current = settings;
    latest.current(automatic);
  }, [wanted, settings, version, again]);
}
