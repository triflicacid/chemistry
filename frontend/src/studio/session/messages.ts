import type {Vec3} from "../../api/types/structure";

/** The protocol version this client speaks. */
export const PROTOCOL_VERSION = 35;

/** A message from the server; a reply carries the sequence it answers. */
export interface ServerEnvelope {
  type: string;
  sequence?: number;
}

/** The greeting a new connection receives. */
export interface SessionReady extends ServerEnvelope {
  type: "session.ready";
  connection_id: string;
  protocol_version: number;
  max_message_bytes: number;
}

/** A rotation as a quaternion. A unit quaternion when it describes a pose. */
export interface Rotation {
  x: number;
  y: number;
  z: number;
  w: number;
}

/**
 * Where the whole molecule sits in the scene.
 * A point at `local` in the molecule is at `rotation.rotate(local) + position` in the scene.
 */
export interface Pose {
  /** Where the molecule's origin is, in angstroms. */
  position: Vec3;
  rotation: Rotation;
}

/** One atom of a session's working graph. */
export interface SessionAtom {
  id: string;
  element: string;
  /** Mass number, or 0 if the atom has none of its own. */
  isotope: number;
  charge: number;
  aromatic: boolean;
  /** In angstroms. */
  position: Vec3;
  /** Hex colour. */
  colour: string;
  /** Van der Waals radius in angstroms. */
  radius: number;
  /** Whether this is a hydrogen the source molecule counted rather than wrote. */
  was_implicit: boolean;
}

/** One bond of a session's working graph, between two of its atoms. */
export interface SessionBond {
  id: string;
  first: string;
  second: string;
  order: BondOrder;
  aromatic: boolean;
}

/** One disconnected part of a session's molecule. */
export interface SessionFragment {
  key: string;
  name: string;
  atoms: string[];
  smiles: string;
  canonical_smiles: string | null;
  formula: SessionFormula;
}

/** One part's formulae. */
export interface SessionFormula {
  /** Every atom counted together, e.g. `C₂H₆O`. */
  molecular: string;
  /** The molecular formula in its simplest whole-number ratio, e.g. `CH₂O` for glucose. */
  empirical: string;
  /** The condensed structural formula, e.g. `CH₃CH₂OH`, or null if it could not be written. */
  condensed: string | null;
}

/** Remember the viewer's camera. */
export interface SessionCamera {
  /** Where the camera is in the scene, in ångströms. */
  position: Vec3;
  /** The point it looks at and orbits, in ångströms. */
  target: Vec3;
  /** Its vertical field of view, in degrees. */
  fov: number;
  /** How far the picture is turned about the way the camera looks, from level, in degrees. */
  roll: number;
}

/** Everything needed to draw a session. */
export interface SessionState extends ServerEnvelope {
  type: "session.state";
  session_id: string;
  version: number;
  source_molecule_id: string;
  saved_molecule_id: string | null;
  /** The molecule as a chemist would write it, which does not name every atom in `atoms`. */
  smiles: string;
  atoms: SessionAtom[];
  bonds: SessionBond[];
  fragments: SessionFragment[];
  locked: string[];
  /** Where the molecule sits in the scene; atom positions are in the molecule's own frame. */
  transform: Pose;
  /** Where the camera was when the molecule was last saved, or null if it never was. */
  camera: SessionCamera | null;
  /** Whether there is an edit to take back. */
  can_undo: boolean;
  /** Whether there is an undone edit to make again. */
  can_redo: boolean;
}

/** An atom and where it is to go. */
export interface AtomMove {
  id: string;
  position: Vec3;
}

/** The answer to an atom patch the session applied. */
export interface PatchAck extends ServerEnvelope {
  type: "atom.patch.ack";
  /** The version the session is at after the patch. */
  version: number;
  status: "applied";
  can_undo: boolean;
  can_redo: boolean;
  /** The stored molecule holding the session's work, which this edit may have just created. */
  saved_molecule_id: string | null;
}

/** A handle drag of a bond's length, torsion or an atom's angle; `value` is absolute, so repeating it is harmless. */
export type BondEdit =
  | {
      kind: "length";
      bond: string;
      /** The length, in angstroms. */
      value: number;
      /** The atom of the bond to leave where it is, or null to hold neither. */
      hold: string | null;
    }
  | {
      kind: "torsion";
      bond: string;
      /** The atom bonded to the bond's first atom that the torsion is measured from. */
      from: string;
      /** The atom bonded to the bond's second atom that the torsion is measured to. */
      to: string;
      /** The torsion, in degrees. */
      value: number;
      hold: string | null;
    }
  | {
      kind: "angle";
      /** The atom the angle is at. */
      centre: string;
      /** One of the two atoms bonded to the centre that the angle is measured between. */
      from: string;
      /** The other. */
      to: string;
      /** The angle, in degrees. */
      value: number;
      /** `from` or `to`, whose side stays where it is, or null to hold neither. */
      hold: string | null;
    };

/** The answer to an applied change of a bond length, torsion or angle. */
export interface BondEditAck extends ServerEnvelope {
  type: "bond.length.ack" | "bond.torsion.ack" | "atom.angle.ack";
  /** The version after the change, unchanged if nothing moved. */
  version: number;
  status: "applied";
  can_undo: boolean;
  can_redo: boolean;
  /** The stored molecule holding the session's work, which this edit may have just created. */
  saved_molecule_id: string | null;
  /** Where each atom the change moved now is. */
  atoms: { id: string; position: Vec3 }[];
}

/** What to change about an atom. */
export interface AtomChange {
  element?: string;
  charge?: number;
  isotope?: number;
}

/** A bond's order. */
export type BondOrder = "SINGLE" | "DOUBLE" | "TRIPLE" | "QUADRUPLE" | "AROMATIC";

/** Where a new atom goes: attached to an atom, or free at a position in the molecule's frame. */
export type AtomPlacement = { attach: string; position?: Vec3 } | { position: Vec3 };

export interface GraphEditAck extends ServerEnvelope {
  type: "atom.set.ack" | "atom.add.ack" | "atom.delete.ack" | "atom.fill.ack" | "bond.add.ack" | "bond.delete.ack" | "bond.order.ack";
  /** The version after the change, unchanged if nothing changed. */
  version: number;
  status: "applied";
  added_atoms: string[];
  added_bonds: string[];
  state: SessionState;
}

/** The answer to a move of the molecule as a whole that the session applied. */
export interface TransformAck extends ServerEnvelope {
  type: "molecule.transform.ack";
  /** The version the session is at after the change. */
  version: number;
  status: "applied";
  can_undo: boolean;
  can_redo: boolean;
  /** The stored molecule holding the session's work, which this edit may have just created. */
  saved_molecule_id: string | null;
}

/** The answer to a mutation on a stale version; the client adopts `state`. */
export interface SessionConflict extends ServerEnvelope {
  type: "conflict";
  /** The version the session is at now. */
  expected_version: number;
  /** The version the refused message said it was based on. */
  base_version: number;
  state: SessionState;
}

/** The answer to a camera the session kept. */
export interface CameraAck extends ServerEnvelope {
  type: "camera.set.ack";
  /** The stored molecule id, which this may have just created. */
  saved_molecule_id: string | null;
}

/** The answer to a lock or unlock the session made. */
export interface LockAck extends ServerEnvelope {
  type: "atom.lock.ack";
  /** The version the session is at after the change. */
  version: number;
  /** Every atom and bond that is now locked, not only the ones this change touched. */
  locked: string[];
  /** The stored molecule holding the session's work, which this change may have just created. */
  saved_molecule_id: string | null;
}

/** One edit in the history. */
export interface HistoryEntry {
  /** What the edit did. */
  label: string;
  /** When it was made, in milliseconds since the epoch. */
  at: number;
}

/** The session's edits, which a point in can be returned to. */
export interface EditHistory extends ServerEnvelope {
  type: "history.list";
  version: number;
  /** How many of the edits are in effect; the ones after it have been undone. */
  position: number;
  /** The edits, the earliest first. */
  entries: HistoryEntry[];
}

/** The answer to an undo or redo: only what it changed, not the whole state. */
export interface EditApplied extends ServerEnvelope {
  type: "edit.applied";
  /** The version the session is at after the step. */
  version: number;
  can_undo: boolean;
  can_redo: boolean;
  saved_molecule_id: string | null;
  /** Where each atom the step touched is now. */
  atoms: { id: string; position: Vec3 }[];
  /** Where the molecule now sits, or null if the step did not move it as a whole. */
  transform: Pose | null;
  /** The whole state if the step changed the graph, otherwise null. */
  state: SessionState | null;
}

/** The answer to an optimise request: it has begun. */
export interface OptimiseStarted extends ServerEnvelope {
  type: "optimise.started";
  operation_id: string;
  /** The version of the session the optimisation is made from. */
  version: number;
}

/** An optimisation's progress, sent at most about ten times a second. */
export interface OptimiseProgress extends ServerEnvelope {
  type: "optimise.progress";
  session_id: string;
  operation_id: string;
  /** How many steps have been taken. */
  iteration: number;
  /** The value being minimised; unitless, and not the strain. */
  energy: number;
}

/** The value an optimisation was minimising after some number of steps. */
export interface EnergyStep {
  /** Steps taken; zero for the starting geometry. */
  iteration: number;
  /** The value, which has no unit. */
  energy: number;
}

/** How an optimisation ended, sent on the server's own initiative. */
export interface OptimiseResult extends ServerEnvelope {
  type: "optimise.result";
  session_id: string;
  operation_id: string;
  /** The version of the session the optimisation was made from. */
  base_version: number;
  /** Only `complete` changes the session, as one undoable edit. */
  status: "complete" | "unchanged" | "failed" | "cancelled";
  /** The version the session is at after it. */
  version: number;
  can_undo: boolean;
  can_redo: boolean;
  saved_molecule_id: string | null;
  /** Where each atom that moved now is, empty unless the status is `complete`. */
  atoms: { id: string; position: Vec3 }[];
  /** Strain before and after, as `geometry.result` measures it; null if it could not be measured. */
  strain_before: number | null;
  strain_after: number | null;
  iterations: number;
  /** The value minimised at every step; empty if it never began. */
  energy_history: EnergyStep[];
  /** Things it could not do as asked. */
  warnings: string[];
  /** Why it failed or was cancelled. */
  message: string | null;
}

/** The answer to a request to stop optimising. */
export interface OptimiseCancelAck extends ServerEnvelope {
  type: "optimise.cancel.ack";
  /** Whether there was an optimisation to stop, which then ends with a `cancelled` result. */
  cancelling: boolean;
}

/** The answer to a charges request; `charges.result` follows. */
export interface ChargesRequestAck extends ServerEnvelope {
  type: "charges.request.ack";
}

/** One atom's partial charge. */
export interface AtomCharge {
  id: string;
  /** In elementary charges. */
  charge: number;
}

/** One Fock build of a self-consistent-field calculation. */
export interface ScfStep {
  /** How many had been built, from 1. */
  iteration: number;
  /** The total energy so far, in hartree. */
  energy: number;
  /** Root-mean-square of the Fock-density commutator; zero at self-consistency. */
  error: number;
}

/** The partial charge of every atom for the geometry at `version`. */
export interface ChargesResult extends ServerEnvelope {
  type: "charges.result";
  session_id: string;
  version: number;
  /** The model the client asked for, which is not always the one that assigned the charges. */
  requested: string;
  status: "complete" | "failed";
  /** The name of the model that assigned the charges; null if the calculation failed. */
  model: string | null;
  /** The charge convention, such as `MULLIKEN`, or `FORMAL` if no model applied; null if it failed. */
  convention: string | null;
  /** Each atom's charge, empty if the calculation failed. */
  charges: AtomCharge[];
  /** Every Fock build in order; empty for formal charges. */
  convergence: ScfStep[];
  /** How long the calculation took, in milliseconds. */
  elapsed_ms: number;
  /** Why the calculation failed, if it did. */
  message: string | null;
}

/** How the charge calculation is getting on; dropped if the session moves on first. */
export interface ChargesProgress extends ServerEnvelope {
  type: "charges.progress";
  session_id: string;
  version: number;
  /** The model the client asked for. */
  requested: string;
  /** The stage of the calculation. */
  stage: "starting" | "integrals" | "iterating";
  /** How many Fock builds have been made, or zero if none has. */
  iteration: number;
  /** The total energy so far in hartree, or null before the first Fock build. */
  energy: number | null;
  /** How far the orbitals are from self-consistent, or null before the first Fock build. */
  error: number | null;
  /** How long the calculation has been running, in milliseconds. */
  elapsed_ms: number;
}

/** The answer to a forces request; `forces.result` follows. */
export interface ForcesRequestAck extends ServerEnvelope {
  type: "forces.request.ack";
}

/** The force on one atom. */
export interface AtomForce {
  id: string;
  /** In hartree per bohr. */
  force: Vec3;
}

/** The total force and torque on one molecule of the session. */
export interface FragmentForce {
  atoms: string[];
  /** The mean position of the molecule's atoms in the session's frame, in angstroms; the torque is about it. */
  centre: Vec3;
  /** In hartree per bohr. */
  force: Vec3;
  /** In hartree. */
  torque: Vec3;
}

/** The energy between two molecules of the session. */
export interface PairEnergy {
  /** An atom of the first molecule, which names it. */
  first: string;
  /** An atom of the second. */
  second: string;
  /** What the energy is made of. */
  terms: EnergyTerms;
  /** The interaction energy of the two in hartree, which is the sum of the terms. */
  energy: number;
}

/** The intermolecular forces on a session's atoms for the geometry at `version`. */
export interface ForcesResult extends ServerEnvelope {
  type: "forces.result";
  session_id: string;
  version: number;
  /** `unavailable` if the session is a single molecule. */
  status: "complete" | "unavailable" | "failed";
  /** The parameterisation of the force field, such as `ECP`. */
  model: string | null;
  /** The total intermolecular energy in hartree. */
  energy: number | null;
  atoms: AtomForce[];
  fragments: FragmentForce[];
  /** The energy between each pair of molecules, split into its parts. */
  interactions: PairEnergy[];
  /** How long the calculation took, in milliseconds. */
  elapsed_ms: number;
  /** Why the forces are unavailable or could not be calculated. */
  message: string | null;
}

/** The answer to a scan request; `scan.result` follows. */
export interface ScanRequestAck extends ServerEnvelope {
  type: "scan.request.ack";
}

/** The parts of an interaction energy, in hartree. */
export interface EnergyTerms {
  nuclear_nuclear: number;
  nuclear_electron: number;
  electron_electron: number;
  exchange_correlation: number;
}

/** The interaction energy at one hydrogen-bond length. */
export interface ScanPoint {
  /** The distance from the hydrogen to the acceptor, in angstroms. */
  distance: number;
  /** The interaction energy of the two molecules, in hartree. */
  energy: number;
  /** Energy of the moved molecule with all others, in hartree; null with only two molecules. */
  energy_with_others: number | null;
  /** What `energy` is made of. */
  terms: EnergyTerms;
  /** The moved molecule's atoms at this distance, in the session's frame. */
  atoms: { id: string; position: Vec3 }[];
}

/** One hydrogen bond, scanned. */
export interface ScanBond {
  /** The heavy atom that gives the hydrogen. */
  donor: string;
  hydrogen: string;
  /** The atom that receives the hydrogen. */
  acceptor: string;
  /** How far the hydrogen is from the acceptor as the geometry is, in angstroms. */
  current: number;
  /** The scan, by increasing distance. */
  points: ScanPoint[];
  /** The lowest-energy distance, in angstroms, refined between points. */
  minimum_distance: number;
  /** The interaction energy there, in hartree. */
  minimum_energy: number;
}

/** The hydrogen-bond scans for the geometry at `version`. */
export interface ScanResult extends ServerEnvelope {
  type: "scan.result";
  session_id: string;
  version: number;
  /** `unavailable` if no hydrogen bond links two molecules. */
  status: "complete" | "unavailable" | "failed";
  /** How many separate molecules the session has. */
  molecules: number;
  /** The bonds scanned, nearest hydrogen-to-acceptor first; empty if no scan. */
  bonds: ScanBond[];
  model: string | null;
  elapsed_ms: number;
  /** Why there is no scan. */
  message: string | null;
}

/** The answer to an orbitals request; `orbitals.result` follows. */
export interface OrbitalsRequestAck extends ServerEnvelope {
  type: "orbitals.request.ack";
}

/** One molecular orbital. */
export interface OrbitalLevel {
  /** Which orbital it is, counting from the lowest in energy at zero. */
  index: number;
  /** In hartree. */
  energy: number;
  /** How many electrons it holds: two, one or none. */
  occupancy: number;
  /** Per atom, in the set's atom order, three shares: s, p, then d and higher. They sum to one. */
  weights: number[];
  /** Pi character from 0 (sigma) to 1 (pi); null if the atoms are not flat enough. */
  pi: number | null;
}

/** A set of orbitals: shared by both spins, or one spin's set. */
export interface OrbitalChannel {
  /** An atom of the molecule, or null for the whole session. */
  fragment: string | null;
  /** `alpha` is spin up and `beta` spin down. */
  spin: "restricted" | "alpha" | "beta";
  /** The index of the highest orbital that holds electrons, or null if none does. */
  homo: number | null;
  /** The atoms the calculation was of, whose order the orbitals' weights follow. */
  atoms: string[];
  /** Root-mean-square distance of the atoms from their best-fit plane, in angstroms; null if under three atoms or collinear. */
  flatness: number | null;
  /** The orbitals, the lowest in energy first. */
  levels: OrbitalLevel[];
}

/** The molecular orbitals for the geometry at `version`. */
export interface OrbitalsResult extends ServerEnvelope {
  type: "orbitals.result";
  session_id: string;
  version: number;
  /** `unavailable` if there are no orbitals of the kind asked for. */
  status: "complete" | "unavailable" | "failed";
  /** The model the client asked for, which is not always the one that was used. */
  requested: string;
  /** An atom of each requested molecule, in order; empty for the whole session. */
  fragments: string[];
  /** The calculation made, or `mixed` if the molecules differed; null if none. */
  model: "rhf" | "uhf" | "rohf" | "mixed" | null;
  /** Electrons treated explicitly: all, less those of any core replaced by a core potential. */
  electrons: number;
  /** The sets of orbitals: one, or a set for each spin in an unrestricted calculation. */
  channels: OrbitalChannel[];
  /** The total energy of the calculation in hartree. */
  total_energy: number | null;
  /** How many Fock builds it took. */
  iterations: number | null;
  elapsed_ms: number;
  /** Why there are no orbitals. */
  message: string | null;
}

/** One orbital to evaluate. */
export interface OrbitalTarget {
  /** An atom of the molecule it is of, or null for the whole session calculated as one. */
  fragment: string | null;
  spin: "restricted" | "alpha" | "beta";
  /** Which orbital of that set, counting from the lowest in energy at zero. */
  orbital: number;
}

/** The answer to an interaction-diagram request; `interaction.result` follows. */
export interface InteractionRequestAck extends ServerEnvelope {
  type: "interaction.request.ack";
}

/** One orbital, without what it is made of. */
export interface InteractionLevel {
  index: number;
  /** In hartree. */
  energy: number;
  occupancy: number;
}

/** A set of orbitals, without what they are made of. */
export interface InteractionChannel {
  spin: "restricted" | "alpha" | "beta";
  homo: number | null;
  levels: InteractionLevel[];
}

/** One calculation's orbitals: everything together, or one molecule on its own. */
export interface InteractionPart {
  /** An atom of the molecule, or null for everything together. */
  fragment: string | null;
  channels: InteractionChannel[];
}

/** An orbital of the whole that is partly an orbital of a molecule. */
export interface InteractionLink {
  spin: "restricted" | "alpha" | "beta";
  /** Which orbital of everything together. */
  whole: number;
  /** An atom of the molecule. */
  fragment: string;
  /** Which orbital of the molecule's set. */
  orbital: number;
  /** How much of the whole's orbital is the molecule's, from zero to one. */
  weight: number;
}

/** How the whole's orbitals are made of its molecules' orbitals, for the geometry at `version`. */
export interface InteractionResult extends ServerEnvelope {
  type: "interaction.result";
  session_id: string;
  version: number;
  /** `unavailable` if there is no diagram to draw, as when there is only one molecule. */
  status: "complete" | "unavailable" | "failed";
  /** The model the client asked for. */
  requested: string;
  /** The kind of calculation that was made, or `mixed`. */
  model: "rhf" | "uhf" | "rohf" | "mixed" | null;
  /** The calculations: everything together first, then each molecule on its own. */
  parts: InteractionPart[];
  links: InteractionLink[];
  elapsed_ms: number;
  /** Why there is no diagram. */
  message: string | null;
}

/** The answer to a field request; `field.result` follows. */
export interface FieldRequestAck extends ServerEnvelope {
  type: "field.request.ack";
}

/** Where the points of a field are: a regular grid in the session's space. */
export interface FieldGridMessage {
  /** Where the point with all indices zero is, in the session's frame, in angstroms. */
  origin: Vec3;
  /** The distance between neighbouring points, in angstroms. */
  spacing: number;
  /** How many points there are along x, y and z. */
  nx: number;
  ny: number;
  nz: number;
}

/** One molecular orbital on a grid, for the geometry at `version`. */
export interface FieldResult extends ServerEnvelope {
  type: "field.result";
  session_id: string;
  version: number;
  status: "complete" | "failed";
  /** Which orbital it is, counting from the lowest in energy at zero. */
  orbital: number;
  /** Which set of orbitals it is of: `restricted`, `alpha` or `beta`. */
  spin: "restricted" | "alpha" | "beta";
  /** An atom of the molecule, or null for the whole session. */
  fragment: string | null;
  /** Grid points, or null if there is no field. */
  grid: FieldGridMessage | null;
  /** The amplitude of each point as base64 little-endian 32-bit floats, x fastest, then y, then z. */
  values: string | null;
  min: number | null;
  max: number | null;
  elapsed_ms: number;
  /** Reason there is no field. */
  message: string | null;
}

/** Acknowledges an electrostatic potential request; `esp.result` follows. */
export interface EspRequestAck extends ServerEnvelope {
  type: "esp.request.ack";
}

/** Acknowledges an NCI request; the data follows as `nci.result`. */
export interface NciRequestAck extends ServerEnvelope {
  type: "nci.request.ack";
}

/** Electron counts for a session and each molecule; sent as the acknowledgement itself. */
export interface ElectronsAck extends ServerEnvelope {
  type: "electrons.request.ack";
  /** Explicitly treated electrons of the whole session, after core potentials. */
  total: number;
  /** Per molecule, keyed by one of its atoms. */
  molecules: { atom: string; electrons: number }[];
}

/** Acknowledges a request to discard cached calculations, with how many were dropped. */
export interface CalculationResetAck extends ServerEnvelope {
  type: "calculation.reset.ack";
  forgotten: number;
}

/** Summary of a Hartree-Fock calculation, sent only when one was actually run. */
export interface CalculationResult extends ServerEnvelope {
  type: "calculation.result";
  session_id: string;
  version: number;
  /** An atom of the molecule, or null for the whole session. */
  fragment: string | null;
  model: "rhf" | "uhf" | "rohf";
  multiplicity: number;
  electrons: number;
  iterations: number;
  /** Total energy, in hartree. */
  energy: number;
  elapsed_ms: number;
}

/** Acknowledges a basins request; the data follows as `basins.result`. */
export interface BasinsRequestAck extends ServerEnvelope {
  type: "basins.request.ack";
}

/** Acknowledges a scalar-field request; the data follows as `scalar.result`. */
export interface ScalarRequestAck extends ServerEnvelope {
  type: "scalar.request.ack";
}

/** Acknowledges a plane request; `plane.result` follows. */
export interface PlaneRequestAck extends ServerEnvelope {
  type: "plane.request.ack";
}

/** The electrostatic potential on a plane for the geometry at `version`; a newer request abandons one in progress. */
export interface PlaneResult extends ServerEnvelope {
  type: "plane.result";
  session_id: string;
  version: number;
  status: "complete" | "failed";
  /** An atom of the molecule as requested, or null for the whole session. */
  fragment: string | null;
  /** The axis the plane is at right angles to, as the client asked. */
  axis: "x" | "y" | "z";
  /** How far along the box in that axis the plane is, from 0 to 1, as the client asked. */
  position: number;
  /**
   * The corners in the session's frame, in angstroms, or null if there is no field.
   * Order: low-low, high-low, high-high, low-high along the plane's two axes (x then y, y then z, z then x).
   */
  corners: Vec3[] | null;
  /** Points along the plane's first axis, and along its second. */
  width: number;
  height: number;
  /** Potential in hartree per elementary charge, encoded like orbital values, first axis fastest. */
  potential: string | null;
  min: number | null;
  max: number | null;
  elapsed_ms: number;
  /** Reason there is no field. */
  message: string | null;
}

/** One electron localisation function basin: a lone pair or a bond. */
export interface BasinMessage {
  id: number;
  /** Maximum position in the structure's frame, in angstroms. */
  attractor: { x: number; y: number; z: number };
  elf: number;
  population: number;
  kind: "lone pair" | "bond" | "multicentre bond" | "unattached";
  atoms: string[];
}

/** The electron localisation function basins for the geometry at `version`. */
export interface BasinsResult extends ServerEnvelope {
  type: "basins.result";
  session_id: string;
  version: number;
  status: "complete" | "failed";
  /** An atom of the molecule as requested, or null for the whole session. */
  fragment: string | null;
  /** Grid points, or null if there is no field. */
  grid: FieldGridMessage | null;
  /** Function value per point, 0 to 1, encoded like orbital values. */
  values: string | null;
  /** Basin index per point, from 1, or 0 for none; same encoding. */
  labels: string | null;
  basins: BasinMessage[];
  elapsed_ms: number;
  /** Reason there is no field. */
  message: string | null;
}

/** Scalar fields the server can compute on a grid. */
export type ScalarFieldName = "density" | "spin" | "intermolecular" | "deformation" | "laplacian" | "elf";

/**
 * One scalar field on a grid for the geometry at `version`.
 * Spin is up minus down, intermolecular is whole minus parts, deformation is molecule minus free atoms, and the Laplacian is negated.
 */
export interface ScalarFieldResult extends ServerEnvelope {
  type: "scalar.result";
  field: ScalarFieldName;
  session_id: string;
  version: number;
  status: "complete" | "failed";
  /** An atom of the molecule as requested, or null for the whole session. */
  fragment: string | null;
  /** Grid points, or null if there is no field. */
  grid: FieldGridMessage | null;
  /** Value per point in the field's unit, encoded like orbital values. */
  values: string | null;
  min: number | null;
  max: number | null;
  elapsed_ms: number;
  /** Reason there is no field. */
  message: string | null;
}

/** The electron density and electrostatic potential on a grid for the geometry at `version`. */
export interface EspResult extends ServerEnvelope {
  type: "esp.result";
  session_id: string;
  version: number;
  status: "complete" | "failed";
  /** An atom of the molecule as requested, or null for the whole session. */
  fragment: string | null;
  /** Grid points, or null if there is no field. */
  grid: FieldGridMessage | null;
  /** Density in electrons per cubic bohr, encoded like orbital values. */
  density: string | null;
  /** Potential in hartree per elementary charge, encoded the same way; NaN away from the density surface. */
  potential: string | null;
  min: number | null;
  max: number | null;
  elapsed_ms: number;
  /** Reason there is no field. */
  message: string | null;
}

/** The two NCI fields on a grid for the geometry at `version`. */
export interface NciResult extends ServerEnvelope {
  type: "nci.result";
  session_id: string;
  version: number;
  status: "complete" | "failed";
  /** An atom of the molecule as requested, or null for the whole session. */
  fragment: string | null;
  /** Grid points, or null if there is no field. */
  grid: FieldGridMessage | null;
  /** Reduced density gradient (unitless), encoded like orbital values; large where there is no density. */
  gradient: string | null;
  /** Density in electrons per cubic bohr, signed by the middle Hessian eigenvalue; same encoding. */
  signed: string | null;
  elapsed_ms: number;
  /** Reason there is no field. */
  message: string | null;
}

/** One term of the geometry beyond its tolerance. */
export interface GeometryFinding {
  kind: "bond" | "angle" | "clash";
  /** The atoms it is between, in order. */
  atoms: string[];
  /** Angstroms for a bond or a clash, degrees for an angle. */
  actual: number;
  /** What it should be, in the same unit. */
  ideal: number;
  /** How many tolerances it strays by. */
  severity: number;
}

/** Two atoms closer than they should be. */
export interface GeometryClash {
  first: string;
  second: string;
  /** Angstroms. */
  distance: number;
  /** The least distance they should keep, in angstroms. */
  contact: number;
}

/** What one atom contributes to the strain. */
export interface AtomStrain {
  id: string;
  strain: number;
}

/** How strained the geometry is, at `version`. */
export interface GeometryResult extends ServerEnvelope {
  type: "geometry.result";
  session_id: string;
  version: number;
  status: "complete" | "failed";
  /** The total strain, zero for a perfect shape; null if the calculation failed. */
  strain: number | null;
  /** The worst terms beyond their tolerance, worst first. */
  findings: GeometryFinding[];
  clashes: GeometryClash[];
  /** Each strained atom's share of the strain. */
  atom_strain: AtomStrain[];
  /** Why the calculation failed, if it did. */
  message: string | null;
}

/** A message the server could not handle, which leaves the connection open. */
export interface SocketError extends ServerEnvelope {
  type: "error";
  /** The type of the message that failed, if the server could read it. */
  answering?: string;
  error: { code: string; message: string };
}

/** The answer to a ping. */
export interface Pong extends ServerEnvelope {
  type: "pong";
}

export type ServerMessage =
  | SessionReady
  | SessionState
  | SessionConflict
  | PatchAck
  | TransformAck
  | BondEditAck
  | GraphEditAck
  | LockAck
  | CameraAck
  | EditApplied
  | OptimiseStarted
  | OptimiseProgress
  | OptimiseResult
  | OptimiseCancelAck
  | GeometryResult
  | ChargesRequestAck
  | ChargesProgress
  | ChargesResult
  | ForcesRequestAck
  | ForcesResult
  | ScanRequestAck
  | ScanResult
  | OrbitalsRequestAck
  | OrbitalsResult
  | FieldRequestAck
  | FieldResult
  | InteractionRequestAck
  | InteractionResult
  | EspRequestAck
  | EspResult
  | NciRequestAck
  | NciResult
  | ScalarRequestAck
  | ElectronsAck
  | CalculationResetAck
  | CalculationResult
  | BasinsRequestAck
  | BasinsResult
  | PlaneRequestAck
  | PlaneResult
  | ScalarFieldResult
  | SocketError
  | Pong;
