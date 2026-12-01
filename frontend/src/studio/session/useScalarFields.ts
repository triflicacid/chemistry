import {useCallback, useEffect, useRef, useState} from "react";
import type {ScalarFieldName, ScalarFieldResult} from "./messages";
import {reason} from "./errors";
import type {SessionLink} from "./useSocket";
import {useWarner} from "./warnings";

/** One scalar field. */
interface Held {
  result: ScalarFieldResult | null;
  /** Request time in ms since the epoch, or null when idle. */
  since: number | null;
  request: (model: string, fragment: string | null, multiplicity: number | null, automatic?: boolean) => void;
}

/** The scalar fields computed on a grid. */
export interface ScalarFields {
  density: ScalarFieldResult | null;
  /** Request time in ms since the epoch, or null when idle. */
  densitySince: number | null;
  /**
   * @param fragment an atom of the molecule, or null for the whole session
   * @param multiplicity null for the lowest the electron count allows
   * @param automatic true when triggered by a session change rather than the user
   */
  requestDensity: (model: string, fragment: string | null, multiplicity: number | null, automatic?: boolean) => void;
  /** Spin-up minus spin-down density. */
  spin: ScalarFieldResult | null;
  spinSince: number | null;
  requestSpin: (model: string, fragment: string | null, multiplicity: number | null, automatic?: boolean) => void;
  /** Whole density minus the molecules' densities separately. */
  intermolecular: ScalarFieldResult | null;
  intermolecularSince: number | null;
  requestIntermolecular: (model: string, fragment: string | null, multiplicity: number | null, automatic?: boolean) => void;
  /** Molecule density minus its free atoms'. */
  deformation: ScalarFieldResult | null;
  deformationSince: number | null;
  requestDeformation: (model: string, fragment: string | null, multiplicity: number | null, automatic?: boolean) => void;
  /** Negative Laplacian of the density: positive where charge is concentrated. */
  laplacian: ScalarFieldResult | null;
  laplacianSince: number | null;
  requestLaplacian: (model: string, fragment: string | null, multiplicity: number | null, automatic?: boolean) => void;
  /** The electron localisation function, 0 to 1. */
  elf: ScalarFieldResult | null;
  elfSince: number | null;
  requestElf: (model: string, fragment: string | null, multiplicity: number | null, automatic?: boolean) => void;
}

/** Keeps one scalar field the server sends. */
function useHeld({ socketRef, held, note, warn }: SessionLink, field: ScalarFieldName): Held {
  const [result, setResult] = useState<ScalarFieldResult | null>(null);
  const [since, setSince] = useState<number | null>(null);
  const warnOnce = useWarner(warn);
  const automatically = useRef(false);

  useEffect(() => {
    const socket = socketRef.current;
    if (!socket) {
      return;
    }

    return socket.on<ScalarFieldResult>("scalar.result", (arrived) => {
      if (arrived.field !== field || (held.current && held.current.session_id !== arrived.session_id)) {
        return;
      }
      setSince(null);
      warnOnce(arrived.status === "complete" ? null : (arrived.message ?? "The field could not be calculated."), automatically.current);
      // ignore results older than the one held
      setResult((before) => (before && before.session_id === arrived.session_id && before.version > arrived.version ? before : arrived));
    });
  }, [held, socketRef, field, warnOnce]);

  const request = useCallback(
    (model: string, fragment: string | null, multiplicity: number | null, automatic = false) => {
      automatically.current = automatic;
      const socket = socketRef.current;
      const base = held.current;
      if (!socket || !base) {
        return;
      }

      setSince(Date.now());
      socket.requestScalarField(base.session_id, field, model, fragment, multiplicity).catch((cause: unknown) => {
        setSince(null);
        note(reason(cause), true);
      });
    },
    [held, note, socketRef, field],
  );

  return { result, since, request };
}

export function useScalarFields(link: SessionLink): ScalarFields {
  const density = useHeld(link, "density");
  const spin = useHeld(link, "spin");
  const intermolecular = useHeld(link, "intermolecular");
  const deformation = useHeld(link, "deformation");
  const laplacian = useHeld(link, "laplacian");
  const elf = useHeld(link, "elf");

  return {
    density: density.result,
    densitySince: density.since,
    requestDensity: density.request,
    spin: spin.result,
    spinSince: spin.since,
    requestSpin: spin.request,
    intermolecular: intermolecular.result,
    intermolecularSince: intermolecular.since,
    requestIntermolecular: intermolecular.request,
    deformation: deformation.result,
    deformationSince: deformation.since,
    requestDeformation: deformation.request,
    laplacian: laplacian.result,
    laplacianSince: laplacian.since,
    requestLaplacian: laplacian.request,
    elf: elf.result,
    elfSince: elf.since,
    requestElf: elf.request,
  };
}
