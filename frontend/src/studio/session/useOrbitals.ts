import {useCallback, useEffect, useState} from "react";
import type {FieldResult, InteractionResult, OrbitalsResult, OrbitalTarget} from "./messages";
import {reason} from "./errors";
import type {SessionLink} from "./useSocket";
import {useWarner} from "./warnings";

/** How many fields are kept. */
const KEPT = 160;

export interface Orbitals {
  /** The orbital energy levels as last reported, or null; they describe `version`. */
  orbitals: OrbitalsResult | null;
  /** When the calculation was asked for, as {@link Date.now}, or null if not under way. */
  orbitalsSince: number | null;
  /**
   * @param model the kind of Hartree-Fock calculation
   * @param fragments an atom of each molecule to calculate alone; empty for the whole session
   * @param spins multiplicity by an atom of each molecule, with the whole session under the empty string
   */
  requestOrbitals: (model: string, fragments: readonly string[], spins: Readonly<Record<string, number>>) => void;
  /** The orbital fields as last reported, one per orbital asked for. */
  fields: readonly FieldResult[];
  /** Whether orbitals have been asked for and have not yet arrived. */
  fieldsAsked: boolean;
  /**
   * @param model the kind of Hartree-Fock calculation
   * @param targets the orbitals to evaluate
   * @param spins as for {@link requestOrbitals}
   */
  requestOrbital: (model: string, targets: readonly OrbitalTarget[], spins: Readonly<Record<string, number>>) => void;
  /** The interaction diagram as last reported, or null. */
  interaction: InteractionResult | null;
  /** When the diagram was asked for, as {@link Date.now}, or null if not under way. */
  interactionSince: number | null;
  /** Asks for how the whole's orbitals are made of each molecule's. */
  requestInteraction: (model: string, spins: Readonly<Record<string, number>>) => void;
}

/** Whether two fields are of the same orbital, molecule and session. */
function sameField(first: FieldResult, second: FieldResult): boolean {
  return first.session_id === second.session_id && first.fragment === second.fragment && first.spin === second.spin && first.orbital === second.orbital;
}

/** Keeps the molecular orbitals the server sends, and asks for them. */
export function useOrbitals({ socketRef, held, note, warn }: SessionLink): Orbitals {
  const warnLevels = useWarner(warn);
  const warnField = useWarner(warn);
  const warnInteraction = useWarner(warn);
  const [orbitals, setOrbitals] = useState<OrbitalsResult | null>(null);
  const [orbitalsSince, setOrbitalsSince] = useState<number | null>(null);
  const [fields, setFields] = useState<readonly FieldResult[]>([]);
  const [fieldsAsked, setFieldsAsked] = useState(false);
  const [interaction, setInteraction] = useState<InteractionResult | null>(null);
  const [interactionSince, setInteractionSince] = useState<number | null>(null);

  useEffect(() => {
    const socket = socketRef.current;
    if (!socket) {
      return;
    }

    const hearLevels = socket.on<OrbitalsResult>("orbitals.result", (result) => {
      if (held.current && held.current.session_id !== result.session_id) {
        return;
      }
      setOrbitalsSince(null);
      warnLevels(result.status === "complete" ? null : (result.message ?? "The orbitals could not be calculated."));
      setOrbitals(result);
    });

    const hearField = socket.on<FieldResult>("field.result", (result) => {
      if (held.current && held.current.session_id !== result.session_id) {
        return;
      }
      setFieldsAsked(false);
      warnField(result.status === "complete" ? null : (result.message ?? "An orbital could not be worked out."));
      // an older version's field is dropped, and one of the same orbital is replaced
      setFields((before) =>
        [...before.filter((each) => each.session_id === result.session_id && each.version === result.version && !sameField(each, result)), result].slice(-KEPT),
      );
    });

    const hearInteraction = socket.on<InteractionResult>("interaction.result", (result) => {
      if (held.current && held.current.session_id !== result.session_id) {
        return;
      }
      setInteractionSince(null);
      warnInteraction(result.status === "complete" ? null : (result.message ?? "The diagram could not be made."));
      setInteraction(result);
    });

    return () => {
      hearLevels();
      hearField();
      hearInteraction();
    };
  }, [held, socketRef, warnLevels, warnField, warnInteraction]);

  const requestOrbitals = useCallback(
    (model: string, fragments: readonly string[], spins: Readonly<Record<string, number>>) => {
      const socket = socketRef.current;
      const base = held.current;
      if (!socket || !base) {
        return;
      }

      setOrbitalsSince(Date.now());
      socket.requestOrbitals(base.session_id, model, fragments, spins).catch((cause: unknown) => {
        setOrbitalsSince(null);
        note(reason(cause), true);
      });
    },
    [held, note, socketRef],
  );

  const requestOrbital = useCallback(
    (model: string, targets: readonly OrbitalTarget[], spins: Readonly<Record<string, number>>) => {
      const socket = socketRef.current;
      const base = held.current;
      if (!socket || !base || targets.length === 0) {
        return;
      }

      setFieldsAsked(true);
      socket.requestOrbital(base.session_id, model, targets, spins).catch((cause: unknown) => {
        setFieldsAsked(false);
        note(reason(cause), true);
      });
    },
    [held, note, socketRef],
  );

  const requestInteraction = useCallback(
    (model: string, spins: Readonly<Record<string, number>>) => {
      const socket = socketRef.current;
      const base = held.current;
      if (!socket || !base) {
        return;
      }

      setInteractionSince(Date.now());
      socket.requestInteraction(base.session_id, model, spins).catch((cause: unknown) => {
        setInteractionSince(null);
        note(reason(cause), true);
      });
    },
    [held, note, socketRef],
  );

  return { orbitals, orbitalsSince, requestOrbitals, fields, fieldsAsked, requestOrbital, interaction, interactionSince, requestInteraction };
}
