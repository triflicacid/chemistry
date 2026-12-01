import type {Vec3} from "../../api/types/structure";
import {
    type AtomChange,
    type AtomPlacement,
    type BasinsRequestAck,
    type BondEditAck,
    type BondOrder,
    type CalculationResetAck,
    type CameraAck,
    type ChargesRequestAck,
    type EditApplied,
    type EditHistory,
    type ElectronsAck,
    type EspRequestAck,
    type FieldRequestAck,
    type ForcesRequestAck,
    type GraphEditAck,
    type InteractionRequestAck,
    type LockAck,
    type NciRequestAck,
    type OptimiseCancelAck,
    type OptimiseStarted,
    type OrbitalsRequestAck,
    type OrbitalTarget,
    type PatchAck,
    type PlaneRequestAck,
    type Pose,
    PROTOCOL_VERSION,
    type ScalarFieldName,
    type ScalarRequestAck,
    type ScanRequestAck,
    type ServerEnvelope,
    type SessionCamera,
    type SessionConflict,
    type SessionReady,
    type SessionState,
    type TransformAck,
} from "./messages";

/** The error the server answered a message with. */
export class StudioError extends Error {
  constructor(
    readonly code: string,
    message: string,
    readonly answering?: string,
  ) {
    super(message);
    this.name = "StudioError";
  }
}

export interface StudioSocketOptions {
  url?: string;
  /** How long the connection may stay quiet before it is pinged. Zero turns pinging off. */
  keepAliveMs?: number;
  /** How long to wait for a reply before giving up on it. */
  requestTimeoutMs?: number;
  /** How long to wait before the first attempt to reconnect. */
  minRetryMs?: number;
  /** The longest the backoff grows to. */
  maxRetryMs?: number;
  /** Told whenever the server greets the connection, including after a reconnect. */
  onReady?: (ready: SessionReady) => void;
  /** Told when the connection drops, before a reconnect is scheduled. */
  onDrop?: (reason: string) => void;
  /** Told when the server greets the connection speaking another protocol, after which the socket gives up on it. */
  onIncompatible?: (error: StudioError) => void;
}

/** A message waiting for its reply. */
interface Pending {
  replyTypes: readonly string[];
  resolve: (message: ServerEnvelope) => void;
  reject: (cause: Error) => void;
  timer: ReturnType<typeof setTimeout>;
}

const DEFAULTS = {
  keepAliveMs: 20_000,
  requestTimeoutMs: 30_000,
  minRetryMs: 500,
  maxRetryMs: 10_000,
};

/** Every message, whatever its type, reaches a listener subscribed to this. */
export const ANY = "*";

/** The Studio editing channel: sends typed messages, matches replies, and reconnects if dropped. */
export class StudioSocket {
  private readonly url: string;
  private readonly options: Required<Omit<StudioSocketOptions, "url" | "onReady" | "onDrop" | "onIncompatible">> &
    Pick<StudioSocketOptions, "onReady" | "onDrop" | "onIncompatible">;

  private socket: WebSocket | null = null;
  private sequence = 0;
  private attempt = 0;
  private wanted = false;
  private readonly listeners = new Map<string, Set<(message: ServerEnvelope) => void>>();
  private readonly pending = new Map<number, Pending>();
  private quiet?: ReturnType<typeof setTimeout>;
  private retry?: ReturnType<typeof setTimeout>;

  constructor(options: StudioSocketOptions = {}) {
    this.url = options.url ?? defaultUrl();
    this.options = { ...DEFAULTS, ...options };
  }

  /** Whether the connection can be written to right now. */
  get isOpen(): boolean {
    return this.socket?.readyState === WebSocket.OPEN;
  }

  /** Opens the connection and resolves with the server's greeting. */
  connect(): Promise<SessionReady> {
    this.wanted = true;
    return new Promise((resolve, reject) => {
      const socket = new WebSocket(this.url);
      this.socket = socket;

      const greeted = this.on<SessionReady>("session.ready", (ready) => {
        greeted();
        if (ready.protocol_version === PROTOCOL_VERSION) {
          resolve(ready);
        } else {
          const mismatched = mismatch(ready.protocol_version);
          console.error(mismatched);
          reject(mismatched);
        }
      });

      socket.addEventListener("message", (event) => this.receive(String(event.data)));

      socket.addEventListener("close", (event) => {
        greeted();
        this.dropped(`${event.code}: ${event.reason || "the connection closed"}`);
        reject(new StudioError("CLOSED", `Cannot reach ${this.url}`));
      });

      socket.addEventListener("error", () => {
        greeted();
        console.error(`Cannot reach ${this.url}`);
        reject(new StudioError("NETWORK", `Cannot reach ${this.url}`));
      });
    });
  }

  /** Closes the connection and stops it reconnecting. */
  close(): void {
    this.wanted = false;
    clearTimeout(this.quiet);
    clearTimeout(this.retry);
    this.fail(new StudioError("CLOSED", "The connection was closed"));
    this.socket?.close();
    this.socket = null;
  }

  /** Subscribes to a type of message, or to {@link ANY} for all; returns the unsubscribe function. */
  on<T extends ServerEnvelope>(type: string, listener: (message: T) => void): () => void {
    const held = listener as (message: ServerEnvelope) => void;
    const forType = this.listeners.get(type) ?? new Set();
    forType.add(held);
    this.listeners.set(type, forType);
    return () => forType.delete(held);
  }

  /** Sends a message and returns the sequence number it carries. */
  send(type: string, payload: Record<string, unknown> = {}): number {
    if (!this.socket || !this.isOpen) {
      throw new StudioError("CLOSED", "The connection is not open");
    }

    const sequence = ++this.sequence;
    this.socket.send(JSON.stringify({ ...payload, type, sequence, protocol_version: PROTOCOL_VERSION }));
    this.rearm();
    return sequence;
  }

  /**
   * Sends a message and resolves with its reply, or rejects with the server's error.
   *
   * @param replyTypes the reply types that settle the request, when more than one is a success, as a mutation that may be answered with a conflict
   */
  request<T extends ServerEnvelope>(
    type: string,
    payload: Record<string, unknown>,
    replyTypes: string | readonly string[],
  ): Promise<T> {
    return new Promise<T>((resolve, reject) => {
      let sequence: number;
      try {
        sequence = this.send(type, payload);
      } catch (cause) {
        console.error(`'${type}' could not be sent:`, cause);
        reject(cause as Error);
        return;
      }

      const timer = setTimeout(() => {
        this.pending.delete(sequence);
        const failure = new StudioError("TIMEOUT", `The server did not answer '${type}' in time`, type);
        console.error(failure);
        reject(failure);
      }, this.options.requestTimeoutMs);

      this.pending.set(sequence, {
        replyTypes: typeof replyTypes === "string" ? [replyTypes] : replyTypes,
        resolve: resolve as (message: ServerEnvelope) => void,
        reject,
        timer,
      });
    });
  }

  /** Opens a session on a stored molecule. */
  openSession(moleculeId: string, conformers?: number): Promise<SessionState> {
    const payload: Record<string, unknown> = { molecule_id: moleculeId };
    if (conformers !== undefined) {
      payload.conformers = conformers;
    }
    return this.request<SessionState>("session.open", payload, "session.state");
  }

  /** Asks for the authoritative state of a session, after a reconnect or a gap in the sequence. */
  resync(sessionId: string, sinceVersion: number): Promise<SessionState> {
    return this.request<SessionState>(
      "session.resync",
      { session_id: sessionId, since_version: sinceVersion },
      "session.state",
    );
  }

  /** Replaces a session's structure with the molecule a SMILES describes; a stale `baseVersion` answers with a conflict. */
  submitSmiles(sessionId: string, baseVersion: number, smiles: string): Promise<SessionState | SessionConflict> {
    return this.request<SessionState | SessionConflict>(
      "smiles.submit",
      { session_id: sessionId, base_version: baseVersion, smiles },
      ["session.state", "conflict"],
    );
  }

  /** Moves atoms; a `commit` of false leaves the move out of the undo history. */
  patchAtoms(
    sessionId: string,
    baseVersion: number,
    atoms: { id: string; position: Vec3 }[],
    commit = true,
  ): Promise<PatchAck | SessionConflict> {
    return this.request<PatchAck | SessionConflict>(
      "atom.patch",
      { session_id: sessionId, base_version: baseVersion, commit, atoms },
      ["atom.patch.ack", "conflict"],
    );
  }

  /**
   * Gives a bond a length in ångströms; the server decides which atoms move.
   *
   * @param hold the atom of the bond to leave where it is, or null to hold neither
   * @param commit false while the change is part of a drag
   */
  setBondLength(sessionId: string, baseVersion: number, bond: string, length: number, hold: string | null, commit = true): Promise<BondEditAck | SessionConflict> {
    return this.request<BondEditAck | SessionConflict>(
      "bond.length",
      { session_id: sessionId, base_version: baseVersion, bond, length, hold, commit },
      ["bond.length.ack", "conflict"],
    );
  }

  /**
   * Gives a bond a torsion in degrees by turning one side of it.
   *
   * @param from the atom bonded to the bond's first atom that the torsion is measured from
   * @param to the atom bonded to the bond's second atom that the torsion is measured to
   * @param hold the atom of the bond whose side stays where it is, or null to hold neither
   * @param commit false while the change is part of a drag
   */
  setBondTorsion(sessionId: string, baseVersion: number, bond: string, from: string, to: string, angle: number, hold: string | null, commit = true): Promise<BondEditAck | SessionConflict> {
    return this.request<BondEditAck | SessionConflict>(
      "bond.torsion",
      { session_id: sessionId, base_version: baseVersion, bond, from, to, angle, hold, commit },
      ["bond.torsion.ack", "conflict"],
    );
  }

  /**
   * Gives an atom's two bonds an angle in degrees by swinging one of them and everything beyond it.
   *
   * @param hold `from` or `to`, whose side stays where it is, or null to hold neither
   * @param commit false while the change is part of a drag
   */
  setAngle(sessionId: string, baseVersion: number, centre: string, from: string, to: string, angle: number, hold: string | null, commit = true): Promise<BondEditAck | SessionConflict> {
    return this.request<BondEditAck | SessionConflict>(
      "atom.angle",
      { session_id: sessionId, base_version: baseVersion, centre, from, to, angle, hold, commit },
      ["atom.angle.ack", "conflict"],
    );
  }

  /** Updates an atom's non-geometric properties; fields left out stay as they are. */
  setAtom(sessionId: string, baseVersion: number, atom: string, change: AtomChange): Promise<GraphEditAck | SessionConflict> {
    return this.graphEdit("atom.set", sessionId, baseVersion, { atom, ...change });
  }

  /**
   * Adds an atom.
   *
   * @param placement the atom to attach it to, or where to put it free, in the molecule's own frame
   */
  addAtom(sessionId: string, baseVersion: number, element: string, placement: AtomPlacement, order: BondOrder): Promise<GraphEditAck | SessionConflict> {
    return this.graphEdit("atom.add", sessionId, baseVersion, { element, order, ...placement });
  }

  /**
   * Deletes atoms and the bonds they are in.
   *
   * @param hydrogens whether to delete too each hydrogen bonded only to a deleted atom
   */
  deleteAtoms(sessionId: string, baseVersion: number, atoms: string[], hydrogens: boolean): Promise<GraphEditAck | SessionConflict> {
    return this.graphEdit("atom.delete", sessionId, baseVersion, { atoms, hydrogens });
  }

  /** Gives atoms the hydrogens that fill their valence; atoms whose valence the server does not know are left alone. */
  fillValences(sessionId: string, baseVersion: number, atoms: string[]): Promise<GraphEditAck | SessionConflict> {
    return this.graphEdit("atom.fill", sessionId, baseVersion, { atoms });
  }

  /** Bonds two atoms where they are. */
  addBond(sessionId: string, baseVersion: number, first: string, second: string, order: BondOrder): Promise<GraphEditAck | SessionConflict> {
    return this.graphEdit("bond.add", sessionId, baseVersion, { first, second, order });
  }

  /** Deletes bonds, leaving their atoms. */
  deleteBonds(sessionId: string, baseVersion: number, bonds: string[]): Promise<GraphEditAck | SessionConflict> {
    return this.graphEdit("bond.delete", sessionId, baseVersion, { bonds });
  }

  /** Gives bonds an order, all in one edit; a bond that has it already is left alone. */
  setBondOrder(sessionId: string, baseVersion: number, bonds: string[], order: BondOrder): Promise<GraphEditAck | SessionConflict> {
    return this.graphEdit("bond.order", sessionId, baseVersion, { bonds, order });
  }

  /**
   * Makes an edit of the graph.
   *
   * @param type the edit's message type; the answer is this followed by `.ack`
   */
  private graphEdit(type: "atom.set" | "atom.add" | "atom.delete" | "atom.fill" | "bond.add" | "bond.delete" | "bond.order", sessionId: string, baseVersion: number, fields: Record<string, unknown>): Promise<GraphEditAck | SessionConflict> {
    return this.request<GraphEditAck | SessionConflict>(type, { session_id: sessionId, base_version: baseVersion, ...fields }, [`${type}.ack`, "conflict"]);
  }

  /**
   * Puts the molecule somewhere in the scene as a whole.
   *
   * @param pose the full pose, not a change to the current one
   * @param commit false while the transform is part of a drag
   */
  transformMolecule(sessionId: string, baseVersion: number, pose: Pose, commit = true): Promise<TransformAck | SessionConflict> {
    return this.request<TransformAck | SessionConflict>(
      "molecule.transform",
      { session_id: sessionId, base_version: baseVersion, commit, position: pose.position, rotation: pose.rotation },
      ["molecule.transform.ack", "conflict"],
    );
  }

  /** Tells the server where the camera is; not an edit, so it names no version, cannot conflict and is not undoable. */
  setCamera(sessionId: string, camera: SessionCamera): Promise<CameraAck> {
    return this.request<CameraAck>(
      "camera.set",
      { session_id: sessionId, position: camera.position, target: camera.target, fov: camera.fov, roll: camera.roll },
      "camera.set.ack",
    );
  }

  /** Locks or unlocks atoms. */
  lockAtoms(sessionId: string, baseVersion: number, atoms: string[], locked: boolean): Promise<LockAck | SessionConflict> {
    return this.request<LockAck | SessionConflict>(
      "atom.lock",
      { session_id: sessionId, base_version: baseVersion, atoms, locked },
      ["atom.lock.ack", "conflict"],
    );
  }

  /** Starts relaxing the geometry; the reply only says it began, and `optimise.progress` and `optimise.result` follow. */
  optimise(sessionId: string, baseVersion: number): Promise<OptimiseStarted | SessionConflict> {
    return this.request<OptimiseStarted | SessionConflict>(
      "optimise.start",
      { session_id: sessionId, base_version: baseVersion },
      ["optimise.started", "conflict"],
    );
  }

  /**
   * Asks for every atom's partial charge; the reply only acknowledges, then `charges.progress` and `charges.result` follow, the latter dropped if the session moves on.
   *
   * @param model the model name, such as `rhf`; the server's choice if omitted
   * @param multiplicity null or omitted for the lowest the electron count allows
   */
  requestCharges(sessionId: string, model?: string, multiplicity?: number | null): Promise<ChargesRequestAck> {
    return this.request<ChargesRequestAck>("charges.request", { session_id: sessionId, ...(model ? { model } : {}), ...(multiplicity ? { multiplicity } : {}) }, "charges.request.ack");
  }

  /** Asks for the force on every atom from the other molecules; the reply only acknowledges, then `forces.result` follows. */
  requestForces(sessionId: string): Promise<ForcesRequestAck> {
    return this.request<ForcesRequestAck>("forces.request", { session_id: sessionId }, "forces.request.ack");
  }

  /** Asks for the interaction energy of two molecules along a hydrogen bond; the reply only acknowledges, then `scan.result` follows. */
  requestScan(sessionId: string): Promise<ScanRequestAck> {
    return this.request<ScanRequestAck>("scan.request", { session_id: sessionId }, "scan.request.ack");
  }

  /**
   * Asks for the orbital energy levels; the reply only acknowledges, then `orbitals.result` follows.
   *
   * @param model `rhf`, `uhf` or `rohf`, or `mulliken` for the server's choice
   * @param fragments an atom of each molecule to calculate on its own; empty for the whole session as one
   * @param spins multiplicity by an atom of each molecule, with the whole session under the empty string
   */
  requestOrbitals(sessionId: string, model: string, fragments: readonly string[], spins: Readonly<Record<string, number>>): Promise<OrbitalsRequestAck> {
    return this.request<OrbitalsRequestAck>("orbitals.request", { session_id: sessionId, model, fragments, multiplicities: spins }, "orbitals.request.ack");
  }

  /**
   * Asks for orbital values on grids round their molecules; the reply only acknowledges, then one `field.result` follows per orbital.
   *
   * @param targets the molecule (an atom of it, or null for the whole session), set and orbital of each
   */
  requestOrbital(sessionId: string, model: string, targets: readonly OrbitalTarget[], spins: Readonly<Record<string, number>>): Promise<FieldRequestAck> {
    return this.request<FieldRequestAck>(
      "field.request",
      { session_id: sessionId, kind: "orbital", model, targets: targets.map(({ fragment, spin, orbital }) => ({ spin, orbital, ...(fragment ? { fragment } : {}) })), multiplicities: spins },
      "field.request.ack",
    );
  }

  /** Asks how the whole's orbitals are made of its molecules' orbitals; the reply only acknowledges, then `interaction.result` follows. */
  requestInteraction(sessionId: string, model: string, spins: Readonly<Record<string, number>>): Promise<InteractionRequestAck> {
    return this.request<InteractionRequestAck>("interaction.request", { session_id: sessionId, model, multiplicities: spins }, "interaction.request.ack");
  }

  /**
   * Asks for the electron density of a session, or of one of its molecules, with its electrostatic potential, on a grid round its atoms.
   * The answer says only that the request was understood: listen for `esp.result`, which the server sends once the session
   * has been left alone and drops if it moves on first.
   *
   * @param sessionId the session to calculate for
   * @param model the kind of Hartree-Fock calculation, as for {@link requestOrbitals}
   * @param fragment an atom of the molecule to calculate, or null for the whole session
   * @param multiplicity the spin multiplicity to calculate it at, or null for the lowest the electron count allows
   */
  requestEsp(sessionId: string, model: string, fragment: string | null, multiplicity: number | null): Promise<EspRequestAck> {
    return this.request<EspRequestAck>("esp.request", { session_id: sessionId, model, ...(fragment ? { fragment } : {}), ...(multiplicity !== null ? { multiplicity } : {}) }, "esp.request.ack");
  }

  /**
   * Requests the electron localisation function basins; the data follows as `basins.result`.
   *
   * @param fragment an atom of the molecule, or null for the whole session
   * @param multiplicity the spin multiplicity to calculate it at, or null for the lowest the electron count allows
   */
  requestBasins(sessionId: string, model: string, fragment: string | null, multiplicity: number | null): Promise<BasinsRequestAck> {
    return this.request<BasinsRequestAck>("basins.request", { session_id: sessionId, model, ...(fragment ? { fragment } : {}), ...(multiplicity !== null ? { multiplicity } : {}) }, "basins.request.ack");
  }

  /**
   * Requests a scalar field on a grid; the data follows as `scalar.result`.
   *
   * @param fragment an atom of the molecule, or null for the whole session
   * @param multiplicity the spin multiplicity to calculate it at, or null for the lowest the electron count allows
   */
  requestScalarField(sessionId: string, field: ScalarFieldName, model: string, fragment: string | null, multiplicity: number | null): Promise<ScalarRequestAck> {
    return this.request<ScalarRequestAck>("scalar.request", { session_id: sessionId, field, model, ...(fragment ? { fragment } : {}), ...(multiplicity !== null ? { multiplicity } : {}) }, "scalar.request.ack");
  }

  /** Requests electron counts for the session and each molecule; answered by the acknowledgement itself. */
  requestElectrons(sessionId: string): Promise<ElectronsAck> {
    return this.request<ElectronsAck>("electrons.request", { session_id: sessionId }, "electrons.request.ack");
  }

  /** Discards the server's cached calculations for a session. */
  resetCalculations(sessionId: string): Promise<CalculationResetAck> {
    return this.request<CalculationResetAck>("calculation.reset", { session_id: sessionId }, "calculation.reset.ack");
  }

  /**
   * Requests the NCI fields on a grid; the data follows as `nci.result`.
   *
   * @param fragment an atom of the molecule, or null for the whole session
   * @param multiplicity the spin multiplicity to calculate it at, or null for the lowest the electron count allows
   */
  requestNci(sessionId: string, model: string, fragment: string | null, multiplicity: number | null): Promise<NciRequestAck> {
    return this.request<NciRequestAck>("nci.request", { session_id: sessionId, model, ...(fragment ? { fragment } : {}), ...(multiplicity !== null ? { multiplicity } : {}) }, "nci.request.ack");
  }

  /**
   * Requests the electrostatic potential on a plane; the data follows as `plane.result`, and a newer request abandons one in progress.
   *
   * @param fragment an atom of the molecule, or null for the whole session
   * @param multiplicity the spin multiplicity to calculate it at, or null for the lowest the electron count allows
   * @param position fraction along the box in `axis`, from 0 to 1
   */
  requestPlane(sessionId: string, model: string, fragment: string | null, multiplicity: number | null, axis: "x" | "y" | "z", position: number): Promise<PlaneRequestAck> {
    return this.request<PlaneRequestAck>(
      "plane.request",
      { session_id: sessionId, model, axis, position, ...(fragment ? { fragment } : {}), ...(multiplicity !== null ? { multiplicity } : {}) },
      "plane.request.ack",
    );
  }

  /** Asks for a session's optimisation to stop, after which it ends with a `cancelled` result. */
  cancelOptimise(sessionId: string): Promise<OptimiseCancelAck> {
    return this.request<OptimiseCancelAck>("optimise.cancel", { session_id: sessionId }, "optimise.cancel.ack");
  }

  /**
   * Takes back or makes again an edit.
   *
   * @param direction which way to step through the session's history
   * @returns the atoms the step moved, or a conflict carrying the state the session is actually in
   */
  step(direction: "undo" | "redo", sessionId: string, baseVersion: number): Promise<EditApplied | SessionConflict> {
    return this.request<EditApplied | SessionConflict>(
      `edit.${direction}`,
      { session_id: sessionId, base_version: baseVersion },
      ["edit.applied", "conflict"],
    );
  }

  /** Lists a session's edits. */
  history(sessionId: string, baseVersion: number): Promise<EditHistory | SessionConflict> {
    return this.request<EditHistory | SessionConflict>(
      "history.list",
      { session_id: sessionId, base_version: baseVersion },
      ["history.list", "conflict"],
    );
  }

  /**
   * Moves a session to a point in its history.
   *
   * @param position how many edits to have in effect
   * @param discard whether to forget the edits after that point instead of keeping them to redo
   */
  rewind(sessionId: string, baseVersion: number, position: number, discard: boolean): Promise<EditApplied | SessionConflict> {
    return this.request<EditApplied | SessionConflict>(
      "history.rewind",
      { session_id: sessionId, base_version: baseVersion, position, discard },
      ["edit.applied", "conflict"],
    );
  }

  /** Forgets every edit in a session's history, leaving the atoms where they are. */
  clearHistory(sessionId: string, baseVersion: number): Promise<EditApplied | SessionConflict> {
    return this.request<EditApplied | SessionConflict>(
      "history.clear",
      { session_id: sessionId, base_version: baseVersion },
      ["edit.applied", "conflict"],
    );
  }

  private receive(text: string): void {
    let message: ServerEnvelope;
    try {
      message = JSON.parse(text) as ServerEnvelope;
    } catch (cause) {
      console.error("The server sent something that is not JSON:", cause, text);
      return;
    }

    this.rearm();

    if (message.type === "session.ready") {
      const ready = message as SessionReady;
      if (ready.protocol_version !== PROTOCOL_VERSION) {
        this.wanted = false;
        this.notify(message);
        this.socket?.close();
        const mismatched = mismatch(ready.protocol_version);
        console.error(mismatched);
        this.options.onIncompatible?.(mismatched);
        return;
      }

      this.attempt = 0;
      this.options.onReady?.(ready);
    }

    this.answer(message);
    this.notify(message);
  }

  /** Settles the request a message is the reply to, if it is one. */
  private answer(message: ServerEnvelope): void {
    const waiting = typeof message.sequence === "number" ? this.pending.get(message.sequence) : undefined;
    if (message.type === "error" && !waiting) {
      console.error("The server sent an error nothing was waiting for:", message);
    }
    if (typeof message.sequence !== "number" || !waiting || (!waiting.replyTypes.includes(message.type) && message.type !== "error")) {
      return;
    }

    this.pending.delete(message.sequence);
    clearTimeout(waiting.timer);

    if (message.type === "error") {
      const failure = message as ServerEnvelope & { answering?: string; error?: { code?: string; message?: string } };
      const error = new StudioError(failure.error?.code ?? "UNKNOWN", failure.error?.message ?? "The server refused the message", failure.answering);
      console.error(error);
      waiting.reject(error);
      return;
    }

    waiting.resolve(message);
  }

  private notify(message: ServerEnvelope): void {
    this.listeners.get(message.type)?.forEach((listener) => listener(message));
    this.listeners.get(ANY)?.forEach((listener) => listener(message));
  }

  /** Gives up on every reply still outstanding. */
  private fail(cause: Error): void {
    this.pending.forEach((waiting) => {
      clearTimeout(waiting.timer);
      waiting.reject(cause);
    });
    this.pending.clear();
  }

  private dropped(reason: string): void {
    this.socket = null;
    clearTimeout(this.quiet);
    console.error(`The connection dropped (${reason})`);
    this.fail(new StudioError("DROPPED", reason));

    if (!this.wanted) {
      return;
    }

    this.options.onDrop?.(reason);

    // the backoff grows with each failed attempt, so a server that is down is not hammered
    const wait = Math.min(this.options.minRetryMs * 2 ** this.attempt, this.options.maxRetryMs);
    this.attempt += 1;
    this.retry = setTimeout(() => {
      if (this.wanted) {
        this.connect().catch(() => undefined);
      }
    }, wait);
  }

  /** Pings once the connection has been quiet for long enough to be worth testing. */
  private rearm(): void {
    clearTimeout(this.quiet);
    if (this.options.keepAliveMs <= 0) {
      return;
    }

    this.quiet = setTimeout(() => {
      if (this.isOpen) {
        this.send("ping");
      }
    }, this.options.keepAliveMs);
  }
}

/** The error to report for a protocol mismatch, saying which side is out of date. */
function mismatch(server: number): StudioError {
  const advice =
    server < PROTOCOL_VERSION
      ? "The server is out of date: restart it."
      : "This page is out of date: reload it.";
  return new StudioError("PROTOCOL_MISMATCH", `This page speaks protocol ${PROTOCOL_VERSION} and the server speaks ${server}. ${advice}`);
}

/** Where the page's own host serves the channel, which the dev server proxies to the backend. */
function defaultUrl(): string {
  if (typeof location === "undefined") {
    throw new StudioError("NO_URL", "There is no page to take a URL from, so one must be given");
  }

  const protocol = location.protocol === "https:" ? "wss:" : "ws:";
  return `${protocol}//${location.host}/ws/studio`;
}
