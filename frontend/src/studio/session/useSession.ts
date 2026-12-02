import {useMemo, useRef} from "react";
import {ChemistryApi} from "../../api/ChemistryApi";
import type {Vec3} from "../../api/types/structure";
import type {
    AtomChange,
    AtomMove,
    AtomPlacement,
    BondEdit,
    BondOrder,
    ChargesProgress,
    ChargesResult,
    ForcesResult,
    GeometryResult,
    HistoryEntry,
    Pose,
    ScanResult,
    SessionCamera,
    SessionState
} from "./messages";
import {useCameraSave} from "./camera";
import type {Activity, EditResult, OptimisationOutcome, Optimising, SessionPhase, SubmitResult} from "./types";
import {type Calculating, useCharges} from "./useCharges";
import {useDrags} from "./useDrags";
import {useForces} from "./useForces";
import {useScan} from "./useScan";
import {type ScalarFields, useScalarFields} from "./useScalarFields";
import {type Esp, useEsp} from "./useEsp";
import {type Basins, useBasins} from "./useBasins";
import {type CalculationInfo, useCalculation} from "./useCalculation";
import {type Nci, useNci} from "./useNci";
import {type Plane, usePlane} from "./usePlane";
import {type Orbitals, useOrbitals} from "./useOrbitals";
import {useEdits} from "./useEdits";
import {useOptimise} from "./useOptimise";
import {type SocketEvents, useSocket} from "./useSocket";

export type {Activity, EditResult, OptimisationOutcome, Optimising, SessionPhase, SubmitResult} from "./types";

export interface Session extends Orbitals, Esp, Nci, Basins, ScalarFields, Plane, CalculationInfo {
  phase: SessionPhase;
  state: SessionState | null;
  /** The optimisation under way, or null if there is none. */
  optimising: Optimising | null;
  /** How the latest optimisation ended, or null if there has been none in this session. */
  outcome: OptimisationOutcome | null;
  /** Strain of the geometry at `version`. */
  geometry: GeometryResult | null;
  /** Partial charges at `version`. */
  charges: ChargesResult | null;
  /** Forces from the other molecules on each atom, at `version`. */
  forces: ForcesResult | null;
  /** When the forces were asked for, as `Date.now`, or null if not under way. */
  calculatingForcesSince: number | null;
  /** Asks for the forces on the session; they arrive as `forces`. */
  requestForces: (automatic?: boolean) => void;
  /** The hydrogen-bond scan, once asked for. */
  scan: ScanResult | null;
  /** When the scan was asked for, as `Date.now`, or null if not under way. */
  scanningSince: number | null;
  /** Asks the server to scan the session as it is now, which arrives as `scan`. */
  requestScan: () => void;
  /** The calculation of the charges that is under way, or null if there is none. */
  calculatingCharges: Calculating | null;
  /** Progress of the charge calculation, or null before the first report. */
  chargesProgress: ChargesProgress | null;
  /**
   * Asks the server for the partial charges of the session as it is now, which arrive as `charges`.
   *
   * @param multiplicity null for the lowest the electron count allows
   */
  requestCharges: (model: string, multiplicity: number | null, automatic?: boolean) => void;
  activity: Activity[];
  /** Stores a molecule written as SMILES and opens a session on it. */
  openSmiles: (smiles: string) => void;
  /** Rebuilds the open session's structure from SMILES text. */
  submitSmiles: (smiles: string) => Promise<SubmitResult>;
  /** Puts an atom at a position, as one edit that can be undone. */
  moveAtom: (id: string, position: Vec3) => Promise<EditResult>;
  /** Changes an atom's non-geometric properties. */
  setAtom: (id: string, change: AtomChange) => Promise<EditResult>;
  /** Adds an atom, attached to an atom or free at a position, as one undoable edit. */
  addAtom: (element: string, placement: AtomPlacement, order: BondOrder) => Promise<EditResult>;
  /** Bonds two atoms where they stand, as one edit that can be undone. */
  addBond: (first: string, second: string, order: BondOrder) => Promise<EditResult>;
  /** Gives a list of bonds an order. */
  setBondOrder: (bonds: string[], order: BondOrder) => Promise<EditResult>;
  /** Deletes atoms and their bonds, and optionally their lone hydrogens, as one undoable edit. */
  deleteAtoms: (ids: string[], hydrogens: boolean) => Promise<EditResult>;
  /** Gives atoms the hydrogens that fill their valence. */
  fillValences: (ids: string[]) => Promise<EditResult>;
  /** Deletes bonds and leaves their atoms, as one edit that can be undone. */
  deleteBonds: (ids: string[]) => Promise<EditResult>;
  /** Gives a bond a length. */
  setBondLength: (bond: string, length: number, hold: string | null) => Promise<EditResult>;
  /** Gives a bond a torsion as one undoable edit; the server refuses ring bonds. */
  setBondTorsion: (bond: string, from: string, to: string, angle: number, hold: string | null) => Promise<EditResult>;
  /** Gives an atom's two bonds an angle as one undoable edit; the server refuses ring bonds. */
  setAngle: (centre: string, from: string, to: string, angle: number, hold: string | null) => Promise<EditResult>;
  /** Reports where a handle dragging a bond has got to. */
  dragBond: (edit: BondEdit) => void;
  /** Ends a bond drag at a value as one undoable edit. */
  dropBond: (edit: BondEdit) => Promise<EditResult>;
  /** Abandons a bond drag, restoring the atoms it moved. */
  cancelBondDrag: () => Promise<EditResult>;
  /** Reports where dragged atoms have got to. */
  dragAtoms: (moves: AtomMove[]) => void;
  /** Ends an atom drag at positions as one undoable edit. */
  dropAtoms: (moves: AtomMove[]) => Promise<EditResult>;
  /** Abandons an atom drag, restoring the atoms. */
  cancelDrag: (moves: AtomMove[]) => Promise<EditResult>;
  /** Puts the molecule somewhere in the scene, as one edit that can be undone. */
  moveMolecule: (pose: Pose) => Promise<EditResult>;
  /** Reports where a dragged molecule has got to. */
  dragMolecule: (pose: Pose) => void;
  /** Ends a molecule drag at a pose as one undoable edit. */
  dropMolecule: (pose: Pose) => Promise<EditResult>;
  /** Abandons a drag of the molecule, putting it back at the pose it was picked up at. */
  cancelMoleculeDrag: (from: Pose) => Promise<EditResult>;
  /** Sends the camera once it has been still for {@link CAMERA_SAVE_MS}; not an undoable edit. */
  saveCamera: (camera: SessionCamera) => void;
  /** Locks or unlocks atoms; saved with the molecule but not undoable. */
  lockAtoms: (ids: string[], locked: boolean) => Promise<EditResult>;
  /** Relaxes the geometry around locked atoms; resolves when it has started, not finished. */
  optimise: () => Promise<EditResult>;
  /** Stops the running optimisation, leaving the structure unchanged. */
  cancelOptimise: () => Promise<void>;
  /** Takes back the latest edit. */
  undo: () => Promise<EditResult>;
  /** Makes the latest undone edit again. */
  redo: () => Promise<EditResult>;
  /** Lists the edits made, or null if they could not be listed. */
  history: () => Promise<{ entries: HistoryEntry[]; position: number } | null>;
  /** Moves to a point in the history; `discard` forgets the later edits instead of keeping them to redo. */
  goTo: (position: number, discard: boolean) => Promise<EditResult>;
  /** Forgets every edit, leaving the structure as it is. */
  clearHistory: () => Promise<EditResult>;
}

/** Composes the hooks for the connection, edits, drags, optimisation and camera. */
export function useSession(client?: ChemistryApi): Session {
  // a fresh client each render would close and reopen the socket
  const api = useMemo(() => client ?? new ChemistryApi(), [client]);

  const events = useRef<SocketEvents>({ reset: () => {}, dropped: () => {} });
  const socket = useSocket(api, events);
  const edits = useEdits(socket);
  const drags = useDrags(socket, edits);
  const { optimising, outcome, optimise, cancelOptimise } = useOptimise(socket, edits, events);
  const saveCamera = useCameraSave(socket);
  const { forces, calculatingSince: calculatingForcesSince, requestForces } = useForces(socket);
  const { scan, scanningSince, requestScan } = useScan(socket);
  const orbitals = useOrbitals(socket);
  const potential = useEsp(socket);
  const contacts = useNci(socket);
  const pairs = useBasins(socket);
  const calculationInfo = useCalculation(socket);
  const scalarFields = useScalarFields(socket);
  const plane = usePlane(socket);
  const { charges, calculating: calculatingCharges, progress: chargesProgress, requestCharges } = useCharges(socket);

  const { phase, state, geometry, activity, openSmiles } = socket;
  const { moveAtom, setAtom, addAtom, addBond, setBondOrder, deleteAtoms, fillValences, deleteBonds, setBondLength, setBondTorsion, setAngle, moveMolecule, lockAtoms, undo, redo, history, goTo, clearHistory, submitSmiles } = edits;

  return {
    phase,
    state,
    optimising,
    outcome,
    geometry,
    forces,
    calculatingForcesSince,
    requestForces,
    scan,
    scanningSince,
    requestScan,
    ...orbitals,
    ...potential,
    ...contacts,
    ...pairs,
    ...calculationInfo,
    ...scalarFields,
    ...plane,
    charges,
    calculatingCharges,
    chargesProgress,
    requestCharges,
    activity,
    openSmiles,
    submitSmiles,
    moveAtom,
    setAtom,
    addAtom,
    addBond,
    setBondOrder,
    deleteAtoms,
    fillValences,
    deleteBonds,
    setBondLength,
    setBondTorsion,
    setAngle,
    ...drags,
    moveMolecule,
    lockAtoms,
    saveCamera,
    optimise,
    cancelOptimise,
    undo,
    redo,
    history,
    goTo,
    clearHistory,
  };
}
