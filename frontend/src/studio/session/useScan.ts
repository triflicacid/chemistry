import {useCallback, useEffect, useState} from "react";
import type {ScanResult} from "./messages";
import {reason} from "./errors";
import type {SessionLink} from "./useSocket";
import {useWarner} from "./warnings";

export interface Scan {
  /** The scan as last reported, or null; it describes `version`. */
  scan: ScanResult | null;
  /** When the calculation was asked for, as {@link Date.now}, or null if not under way. */
  scanningSince: number | null;
  /** Asks the server to scan the session as it is now. */
  requestScan: () => void;
}

/** Keeps the scan of a hydrogen bond the server sends, and asks for it. */
export function useScan({ socketRef, held, note, warn }: SessionLink): Scan {
  const warnOnce = useWarner(warn);
  const [scan, setScan] = useState<ScanResult | null>(null);
  const [scanningSince, setScanningSince] = useState<number | null>(null);

  useEffect(() => {
    const socket = socketRef.current;
    if (!socket) {
      return;
    }

    return socket.on<ScanResult>("scan.result", (result) => {
      if (held.current && held.current.session_id !== result.session_id) {
        return;
      }
      setScanningSince(null);
      warnOnce(result.status === "complete" ? null : (result.message ?? "The scan could not be made."));
      setScan(result);
    });
  }, [held, socketRef, warnOnce]);

  const requestScan = useCallback(() => {
    const socket = socketRef.current;
    const base = held.current;
    if (!socket || !base) {
      return;
    }

    setScanningSince(Date.now());
    socket.requestScan(base.session_id).catch((cause: unknown) => {
      setScanningSince(null);
      note(reason(cause), true);
    });
  }, [held, note, socketRef]);

  return { scan, scanningSince, requestScan };
}
