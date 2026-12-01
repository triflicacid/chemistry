import {
    Box3,
    Color,
    Group,
    Mesh,
    MeshBasicMaterial,
    MeshStandardMaterial,
    type Object3D,
    Ray,
    Raycaster,
    type Sprite,
    Vector3
} from "three";
import type {Vec3} from "../../../api/types/structure";
import {aromaticCentres} from "../../../render/aromatic";
import {type BondEnds, buildBond, type Style} from "../../../render/bonds";
import {disposeMaterials} from "../../../render/dispose";
import {ACTIVE_TINT, applyTints, END_TINTS, HELD_TINT, HOVER_TINT, SELECTED_TINT} from "../../../render/emphasis";
import {type Part, PartRegistry} from "../../../render/parts";
import type {Primitives} from "../../../render/primitives";
import type {Stage} from "../../../render/stage";
import type {SessionAtom, SessionBond, SessionState} from "../../session/messages";
import type {ItemSet, PartItem} from "../../models/items";
import {type Emphasis, NO_ITEMS} from "../../models/items";
import {atomRadius, BEAD, isThin, PICK_ATOM, PICK_BOND} from "./styles";

/** A bond whose ends are atom-list indices, in the form the shared drawing code takes. */
export interface Link extends BondEnds {
  bond: SessionBond;
}

/** An atom's drawn ball, optional pick proxy and badge. */
export interface AtomNode {
  atom: SessionAtom;
  index: number;
  /** Atom position in the molecule's frame; the ball and charge badge read it, so moving it moves them. */
  at: Vector3;
  ball: Mesh;
  /** Ball radius when nothing is tinted. */
  radius: number;
  /** Invisible pick sphere for atoms whose ball is too small to point at, else null. */
  pick: Mesh | null;
  badge: Sprite | null;
  /** Indices of the bonded atoms. */
  neighbours: number[];
}

/** A bond and its current drawing, null while it draws nothing. */
export interface BondNode {
  link: Link;
  drawn: { group: Group; part: Part } | null;
}

/** A fingerprint of everything that decides how a state is drawn except atom positions. */
export function structureKeyOf(state: SessionState): string {
  const atoms = state.atoms.map((atom) => `${atom.id}:${atom.element}:${atom.charge}:${atom.colour}:${atom.radius}`);
  const bonds = state.bonds.map((bond) => `${bond.id}:${bond.first}:${bond.second}:${bond.order}`);
  return `${atoms.join(",")}|${bonds.join(",")}`;
}

/** The molecule's atoms and bonds as three.js objects in one group, with tints, badges and picking. */
export class MoleculeScene {
  readonly content = new Group();
  atoms: AtomNode[] = [];
  bonds: BondNode[] = [];
  atomById = new Map<string, AtomNode>();
  /** What is tinted; kept across redraws as atoms move. */
  emphasis: Emphasis = { selected: NO_ITEMS, active: NO_ITEMS, hover: NO_ITEMS };
  /** Whether selected items are left undrawn, with no lengths or names for them or for hover; hover is still tinted. */
  plain = false;
  /** Whether to label lengths of the selection and name atoms of the selection or hover. */
  measured = true;
  locked: ReadonlySet<string> = new Set();
  /** A fingerprint of everything about the structure except atom positions. */
  structureKey = "";
  /** How atoms and bonds are drawn; a change takes effect on the next build. */
  style: Style = "ball_and_stick";
  /** Per-atom colour overriding the element's, or null to use element colours. */
  private atomColours: ReadonlyMap<string, string> | null = null;
  /** Partial charges and the magnitude (elementary charges) above which an atom is labelled polar, or null to label none. */
  private polarity: { charges: ReadonlyMap<string, number>; threshold: number } | null = null;
  /** The δ+ and δ− labels drawn now. */
  private polarBadges: Sprite[] = [];

  private readonly registry = new PartRegistry();
  private readonly raycaster = new Raycaster();
  /** The padlock on each locked atom. */
  private lockBadges = new Map<string, Sprite>();
  private bondsOf = new Map<number, BondNode[]>();
  private ringCentres = new Map<Link, Vector3>();
  /** Bonded atoms of each atom, by atom-list index, in the form the drawing code takes. */
  private neighbourMap = new Map<number, number[]>();

  constructor(
    private readonly stage: Stage,
    private readonly kit: Primitives,
  ) {}

  /** A copy of an atom's position by atom-list index, since the drawing code mutates the points it is given. */
  private readonly point = (index: number): Vector3 => (this.atoms[index]?.at ?? new Vector3()).clone();

  /** Draws a state; anything previously drawn must have been cleared. */
  build(state: SessionState): void {
    const index = new Map(state.atoms.map((atom, i) => [atom.id, i]));
    // styles that draw bonded atoms small or not at all still draw an atom with no bonds
    const bonded = new Set(state.bonds.flatMap((bond) => [bond.first, bond.second]));
    this.atoms = state.atoms.map((atom, i) => this.drawAtom(atom, i, bonded.has(atom.id)));
    this.atomById = new Map(this.atoms.map((node) => [node.atom.id, node]));

    const links: Link[] = [];
    for (const bond of state.bonds) {
      const first = index.get(bond.first);
      const second = index.get(bond.second);
      if (first !== undefined && second !== undefined) {
        links.push({ bond, first, second, order: bond.order });
      }
    }
    for (const link of links) {
      this.atoms[link.first]?.neighbours.push(link.second);
      this.atoms[link.second]?.neighbours.push(link.first);
    }

    this.neighbourMap = new Map(this.atoms.map((node) => [node.index, node.neighbours]));
    this.ringCentres = aromaticCentres(links, this.point);
    this.bonds = links.map((link) => ({ link, drawn: null }));
    this.bondsOf = new Map();
    for (const bond of this.bonds) {
      for (const end of [bond.link.first, bond.link.second]) {
        this.bondsOf.set(end, [...(this.bondsOf.get(end) ?? []), bond]);
      }
      this.redraw(bond);
    }
    this.drawPolarity();
    this.refreshEmphasis();
  }

  private drawAtom(atom: SessionAtom, index: number, bonded: boolean): AtomNode {
    const at = new Vector3(atom.position.x, atom.position.y, atom.position.z);
    const radius = atomRadius(atom.radius, this.style, bonded);
    const ball = new Mesh(this.kit.sphereGeometry, this.kit.solid(new Color(this.atomColours?.get(atom.id) ?? atom.colour)));
    ball.position.copy(at);
    ball.scale.setScalar(radius);
    ball.visible = radius > 0;
    this.registry.add("atom", null, { element: atom.element }, ball, atom.id);
    this.content.add(ball);

    // too small to point at, so an invisible sphere stands in
    let pick: Mesh | null = null;
    if (isThin(this.style)) {
      pick = new Mesh(this.kit.sphereGeometry, new MeshBasicMaterial({ colorWrite: false, depthWrite: false }));
      pick.position.copy(at);
      pick.scale.setScalar(PICK_ATOM);
      this.registry.add("atom", null, { element: atom.element }, pick, atom.id);
      this.content.add(pick);
    }

    let badge: Sprite | null = null;
    if (atom.charge !== 0) {
      badge = this.kit.labels.chargeBadge(this.content, atom.charge, at, Math.max(radius, BEAD));
      this.content.add(badge);
    }
    return { atom, index, at, ball, radius, pick, badge, neighbours: [] };
  }

  /**
   * Overrides atom colours, persisting across rebuilds.
   *
   * @param colours colour by atom id; atoms not named keep their element's colour, and null restores element colours
   */
  colourAtoms(colours: ReadonlyMap<string, string> | null): void {
    this.atomColours = colours;
    for (const node of this.atoms) {
      const material = node.ball.material;
      if (material instanceof MeshStandardMaterial) {
        material.color.set(colours?.get(node.atom.id) ?? node.atom.colour);
      }
    }

    // bonds are half-coloured by each end atom, so they are redrawn, which also drops their tint
    this.bonds.forEach((bond) => this.redraw(bond));
    this.refreshEmphasis();
  }

  /**
   * Labels strongly positive (δ+) or negative (δ−) atoms, persisting across rebuilds; atoms with a formal charge are skipped since their badge says it.
   *
   * @param charges partial charge by atom id, or null to label none
   * @param threshold magnitude in elementary charges a partial charge must reach to be labelled
   */
  labelPolarity(charges: ReadonlyMap<string, number> | null, threshold: number): void {
    this.polarity = charges ? { charges, threshold } : null;
    this.drawPolarity();
  }

  /** Redraws the polarity labels. */
  private drawPolarity(): void {
    for (const badge of this.polarBadges) {
      this.content.remove(badge);
      badge.material.dispose();
    }
    this.polarBadges = [];

    if (this.polarity) {
      const { charges, threshold } = this.polarity;
      for (const node of this.atoms) {
        const charge = charges.get(node.atom.id);
        if (node.atom.charge !== 0 || charge === undefined || Math.abs(charge) < threshold) {
          continue;
        }
        const badge = this.kit.labels.polarBadge(this.content, charge > 0, node.at, this.radiusOf(node));
        this.content.add(badge);
        this.polarBadges.push(badge);
      }
    }
    this.stage.requestRender();
  }

  radiusOf(node: AtomNode): number {
    return Math.max(node.radius, isThin(this.style) ? BEAD : 0);
  }

  /** Redraws a bond from the current atom positions, replacing the old drawing. */
  private redraw(bond: BondNode): void {
    if (bond.drawn) {
      this.content.remove(bond.drawn.group);
      disposeMaterials(bond.drawn.group);
      this.registry.remove(bond.drawn.part);
      bond.drawn = null;
    }

    const group = buildBond(
      this.kit,
      bond.link,
      this.atoms.map((node) => ({ ...node.atom, colour: this.atomColours?.get(node.atom.id) ?? node.atom.colour })),
      this.style,
      this.point,
      this.neighbourMap,
      this.ringCentres.get(bond.link),
    );
    if (!group) {
      return;
    }
    // thin bonds are picked by an invisible cylinder along them
    if (isThin(this.style)) {
      const proxy = new MeshBasicMaterial({ colorWrite: false, depthWrite: false });
      group.add(this.kit.cylinder(this.point(bond.link.first), this.point(bond.link.second), PICK_BOND, proxy));
    }
    const part = this.registry.add("bond", null, { order: bond.link.order.toLowerCase() }, group, bond.link.bond.id);
    this.registry.claimChildren(part);
    this.content.add(group);
    bond.drawn = { group, part };
  }

  /** Removes everything drawn. */
  clear(): void {
    disposeMaterials(this.content);
    this.content.clear();
    this.registry.clear();
    this.atoms = [];
    this.bonds = [];
    this.lockBadges = new Map();
    this.polarBadges = [];
    this.atomById = new Map();
    this.bondsOf = new Map();
    this.ringCentres = new Map();
    this.neighbourMap = new Map();
  }

  /**
   * Moves atoms, redrawing them and only the bonds their positions affect.
   *
   * @param moves atom id and new position; unknown ids and atoms already there are skipped
   * @returns whether any atom moved
   */
  moveAtoms(moves: Iterable<readonly [string, Vec3]>): boolean {
    const moved = new Set<AtomNode>();
    for (const [id, position] of moves) {
      const node = this.atomById.get(id);
      if (node && (node.at.x !== position.x || node.at.y !== position.y || node.at.z !== position.z)) {
        node.at.set(position.x, position.y, position.z);
        node.ball.position.copy(node.at);
        node.pick?.position.copy(node.at);
        moved.add(node);
      }
    }
    if (moved.size === 0) {
      return false;
    }

    // extra bond lines fan towards neighbouring atoms, so bonds one step out turn too
    const affected = new Set<BondNode>();
    for (const node of moved) {
      for (const index of [node.index, ...node.neighbours]) {
        this.bondsOf.get(index)?.forEach((bond) => affected.add(bond));
      }
    }
    if ([...affected].some((bond) => bond.link.order === "AROMATIC")) {
      // a ring's centre is the mean of the whole ring, so every aromatic bond may shift
      this.ringCentres = aromaticCentres(this.bonds.map((bond) => bond.link), this.point);
      this.bonds.filter((bond) => bond.link.order === "AROMATIC").forEach((bond) => affected.add(bond));
    }
    affected.forEach((bond) => this.redraw(bond));
    this.refreshEmphasis();
    return true;
  }

  /** Adds a padlock to each locked atom and removes it from the rest. */
  refreshLocks(): void {
    for (const [id, badge] of this.lockBadges) {
      if (!this.locked.has(id) || !this.atomById.has(id)) {
        this.content.remove(badge);
        badge.material.dispose();
        this.lockBadges.delete(id);
      }
    }

    for (const id of this.locked) {
      const node = this.atomById.get(id);
      if (node && !this.lockBadges.has(id)) {
        const badge = this.kit.labels.lockBadge(this.content, node.at, Math.max(node.radius, BEAD));
        this.content.add(badge);
        this.lockBadges.set(id, badge);
      }
    }
  }

  /** Tints selected, active and hovered parts; hover overrides active, which overrides selected. */
  refreshEmphasis(): void {
    const { selected, active, hover } = this.emphasis;
    const ends = new Map((this.emphasis.ends ?? []).map((end) => [end.id, END_TINTS[end.colour - 1]]));
    const held = this.emphasis.held ?? NO_ITEMS;
    const tints = new Map<Object3D, Color>();
    for (const part of this.registry.parts) {
      const id = part.ref.id;
      if (id === undefined) {
        continue;
      }
      const among = (set: ItemSet) => (part.ref.kind === "atom" ? set.atoms : set.bonds).has(id);
      const end = part.ref.kind === "atom" ? ends.get(id) : undefined;
      const tint = among(hover) ? HOVER_TINT : end ? end : among(held) ? HELD_TINT : this.plain ? null : among(active) ? ACTIVE_TINT : among(selected) ? SELECTED_TINT : null;
      if (tint) {
        tints.set(part.object, tint);
      }
    }
    applyTints(this.registry.parts, tints);

    // in styles that draw an atom small or not at all, hover or selection swells a bead
    if (isThin(this.style)) {
      for (const node of this.atoms) {
        const tinted = tints.has(node.ball);
        const radius = tinted ? Math.max(node.radius, BEAD) : node.radius;
        node.ball.scale.setScalar(radius);
        node.ball.visible = radius > 0;
      }
    }
    this.stage.requestRender();
  }

  /** An atom's position in the scene, which differs from its position in the molecule's frame once the molecule has moved. */
  worldOf(node: AtomNode): Vector3 {
    return this.content.localToWorld(node.at.clone());
  }

  /** Converts a scene-space ray into the molecule's frame, where atoms are placed. */
  localRay(ray: Ray): Ray {
    const inverse = this.content.quaternion.clone().invert();
    return new Ray(this.content.worldToLocal(ray.origin.clone()), ray.direction.clone().applyQuaternion(inverse));
  }

  /** Where the pointer's ray first meets a drawn part, in the scene, or undefined on a miss. */
  hitPoint(event: PointerEvent): Vector3 | undefined {
    return this.registry.cast(this.raycaster, this.stage.camera, this.stage.pointer(event))?.point;
  }

  /** The part under the pointer, or null. */
  pickAt(event: PointerEvent): PartItem | null {
    const hit = this.registry.cast(this.raycaster, this.stage.camera, this.stage.pointer(event));
    const id = hit?.part.ref.id;
    return hit && id !== undefined ? { kind: hit.part.ref.kind, id } : null;
  }

  /** The centre of the box round every atom, in the scene, or the origin if none is drawn. */
  middleOfAtoms(): Vector3 {
    const box = new Box3();
    this.atoms.forEach((node) => box.expandByPoint(this.worldOf(node)));
    return box.isEmpty() ? new Vector3() : box.getCenter(new Vector3());
  }
}
