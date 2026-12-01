import {useCallback, useEffect, useRef, useState} from "react";
import type {BasinsResult} from "./messages";
import {reason} from "./errors";
import type {SessionLink} from "./useSocket";
import {useWarner} from "./warnings";

export interface Basins {
  /** The electron localisation function basins. */
  basins: BasinsResult | null;
  /** Request time in ms since the epoch, or null when idle. */
  basinsSince: number | null;
  /**
   * @param fragment an atom of the molecule, or null for the whole session
   * @param multiplicity null for the lowest the electron count allows
   * @param automatic true when triggered by a session change rather than the user
   */
  requestBasins: (model: string, fragment: string | null, multiplicity: number | null, automatic?: boolean) => void;
}

export function useBasins({ socketRef, held, note, warn }: SessionLink): Basins {
  const warnOnce = useWarner(warn);
  const automatically = useRef(false);
  const [basins, setBasins] = useState<BasinsResult | null>(null);
  const [basinsSince, setBasinsSince] = useState<number | null>(null);

  useEffect(() => {
    const socket = socketRef.current;
    if (!socket) {
      return;
    }

    return socket.on<BasinsResult>("basins.result", (result) => {
      if (held.current && held.current.session_id !== result.session_id) {
        return;
      }
      setBasinsSince(null);
      warnOnce(result.status === "complete" ? null : (result.message ?? "The electron pairs could not be calculated."), automatically.current);
      // ignore results older than the one held
      setBasins((before) => (before && before.session_id === result.session_id && before.version > result.version ? before : result));
    });
  }, [held, socketRef, warnOnce]);

  const requestBasins = useCallback(
    (model: string, fragment: string | null, multiplicity: number | null, automatic = false) => {
      automatically.current = automatic;
      const socket = socketRef.current;
      const base = held.current;
      if (!socket || !base) {
        return;
      }

      setBasinsSince(Date.now());
      socket.requestBasins(base.session_id, model, fragment, multiplicity).catch((cause: unknown) => {
        setBasinsSince(null);
        note(reason(cause), true);
      });
    },
    [held, note, socketRef],
  );

  return { basins, basinsSince, requestBasins };
}
