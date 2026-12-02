import type {Vec3} from "../../api/types/structure";
import type {BondEditAck, EditApplied, OptimiseResult, PatchAck, Pose, SessionState} from "./messages";

/**
 * The state after an accepted change, patched onto `base`.
 * A step that changed the graph carries the whole state, which is adopted as it is.
 *
 * @param transform where the molecule now sits, if the change moved it as a whole
 */
export function applyAck(base: SessionState, moves: { id: string; position: Vec3 }[], ack: PatchAck | BondEditAck | EditApplied | OptimiseResult, transform: Pose | null = null): SessionState {
  if ("state" in ack && ack.state) {
    return ack.state;
  }

  const to = new Map(moves.map((move) => [move.id, move.position]));
  return {
    ...base,
    transform: transform ?? base.transform,
    version: ack.version,
    can_undo: ack.can_undo,
    can_redo: ack.can_redo,
    saved_molecule_id: ack.saved_molecule_id,
    atoms: base.atoms.map((atom) => {
      const position = to.get(atom.id);
      return position ? { ...atom, position } : atom;
    }),
  };
}
