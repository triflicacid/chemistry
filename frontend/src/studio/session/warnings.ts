import {useCallback, useEffect, useRef} from "react";

/**
 * Warns that something cannot be done, skipping an automatic result that repeats the previous reason.
 *
 * @returns a function taking the reason (null if it was done) and whether the request was automatic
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
 * Asks whenever it is wanted and the session changes, marking asks caused only by a session change as automatic.
 *
 * @param settings a string that differs whenever the request's settings do
 * @param ask asks for it, told whether the ask is automatic
 * @param again a string that also triggers an ask, counted as automatic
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
