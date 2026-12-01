import type {Vec3} from "../../api/types/structure";
import type {Hold} from "../geometry/bondLength";
import {clampRing} from "../geometry/ring";
import type {BondOrder} from "../session/messages";
import type {Constraint} from "../viewport/handles/dragPlane";
import {Observable} from "./observable";

export type Tool = "select" | "move" | "rotate" | "edit" | "pan";

/** The tools in the order the toolbar lists them. */
export const TOOL_ORDER: readonly Tool[] = ["select", "move", "rotate", "edit", "pan"];

/** The rotate tool turns the whole molecule about a pivot, or something inside it: a clicked bond's torsion or a clicked atom's angle. */
export type RotateTarget = "molecule" | "internal";

/** What a click does with the edit tool. */
export type EditClick = "add" | "ring" | "select";

/** Whether constraints and handles use the scene's axes or the molecule's own. */
export type Space = "world" | "local";

/** The point a molecule turns about, and where its handles sit. */
export type Pivot = "anchor" | "centre" | "origin" | "point";

/** A torsion: its bond and the atom at each end it is measured from. */
export interface TorsionView {
  bond: string;
  first: string;
  second: string;
}

/** An angle: its atom and the two bonded atoms it is measured between. */
export interface AngleView {
  centre: string;
  from: string;
  to: string;
}

export interface ToolState {
  tool: Tool;
  constraint: Constraint;
  space: Space;
  pivot: Pivot;
  rotateTarget: RotateTarget;
  /** The pivot when it is `point`, in the scene, in ångströms. */
  point: Vec3;
  /** The bond the rotate tool turns the molecule about, or null to turn it freely about the pivot. */
  axis: string | null;
  /** Whether strain is marked in the viewport and detailed for the selection. */
  strain: boolean;
  /** Whether moving an atom carries its bonded hydrogens; a convenience, nothing is locked. */
  carryHydrogens: boolean;
  /** Whether a dragged atom snaps to the grid, while one is shown. */
  snap: boolean;
  /** The torsion marked in the viewport, or null for none. */
  torsion: TorsionView | null;
  /** The angle marked in the viewport, or null for none. */
  angle: AngleView | null;
  /** The pi systems marked: the label of the ring shown, and the clouds turned on, which stay until turned off. */
  system: { label: string | null; clouds: readonly string[] };
  /** Which atom of a bond stays put when the bond is lengthened or turned. */
  hold: Hold;
  editClick: EditClick;
  /** How many atoms the ring the edit tool grows has. */
  ringSize: number;
  /** The element symbol the edit tool adds. */
  element: string;
  /** The order of the bond the edit tool makes. */
  bondOrder: BondOrder;
}

/** The tool in use and what a move is held to. */
export class ToolModel extends Observable<ToolState> {
  constructor() {
    super({ tool: "select", constraint: "free", space: "world", pivot: "anchor", rotateTarget: "molecule", point: { x: 0, y: 0, z: 0 }, axis: null, strain: false, carryHydrogens: false, snap: false, torsion: null, angle: null, system: { label: null, clouds: [] }, hold: "first", editClick: "add", ringSize: 6, element: "C", bondOrder: "SINGLE" });
  }

  /** Switches tool, keeping the constraint. */
  use(tool: Tool): void {
    if (this.get().tool !== tool) {
      this.set({ ...this.get(), tool });
    }
  }

  constrain(constraint: Constraint): void {
    if (this.get().constraint !== constraint) {
      this.set({ ...this.get(), constraint });
    }
  }

  useSpace(space: Space): void {
    if (this.get().space !== space) {
      this.set({ ...this.get(), space });
    }
  }

  pivotOn(pivot: Pivot): void {
    if (this.get().pivot !== pivot) {
      this.set({ ...this.get(), pivot });
    }
  }

  /** Sets the bond to turn the molecule about; null turns it freely about the pivot. */
  turnAbout(bond: string | null): void {
    if (this.get().axis !== bond) {
      this.set({ ...this.get(), axis: bond });
    }
  }

  rotateTarget(target: RotateTarget): void {
    if (this.get().rotateTarget !== target) {
      this.set({ ...this.get(), rotateTarget: target });
    }
  }

  showStrain(on: boolean): void {
    if (this.get().strain !== on) {
      this.set({ ...this.get(), strain: on });
    }
  }

  carry(on: boolean): void {
    if (this.get().carryHydrogens !== on) {
      this.set({ ...this.get(), carryHydrogens: on });
    }
  }

  snapToGrid(on: boolean): void {
    if (this.get().snap !== on) {
      this.set({ ...this.get(), snap: on });
    }
  }

  holding(hold: Hold): void {
    if (this.get().hold !== hold) {
      this.set({ ...this.get(), hold });
    }
  }

  clickTo(editClick: EditClick): void {
    if (this.get().editClick !== editClick) {
      this.set({ ...this.get(), editClick });
    }
  }

  /** Sets the ring size, clamped to the sizes a ring can be drawn with. */
  ringSizeTo(ringSize: number): void {
    const size = clampRing(ringSize);
    if (this.get().ringSize !== size) {
      this.set({ ...this.get(), ringSize: size });
    }
  }

  addElement(element: string): void {
    if (this.get().element !== element) {
      this.set({ ...this.get(), element });
    }
  }

  bondWith(bondOrder: BondOrder): void {
    if (this.get().bondOrder !== bondOrder) {
      this.set({ ...this.get(), bondOrder });
    }
  }

  showTorsion(torsion: TorsionView | null): void {
    const was = this.get().torsion;
    if (was?.bond !== torsion?.bond || was?.first !== torsion?.first || was?.second !== torsion?.second) {
      this.set({ ...this.get(), torsion });
    }
  }

  showAngle(angle: AngleView | null): void {
    const was = this.get().angle;
    if (was?.centre !== angle?.centre || was?.from !== angle?.from || was?.to !== angle?.to) {
      this.set({ ...this.get(), angle });
    }
  }

  /** Sets the ring whose pi system is labelled; null for none. */
  showSystem(ring: string | null): void {
    const { system } = this.get();
    if (system.label !== ring) {
      this.set({ ...this.get(), system: { ...system, label: ring } });
    }
  }

  /** Turns a ring's pi cloud on or off; it stays drawn whatever is selected. */
  showCloud(ring: string, on: boolean): void {
    const { system } = this.get();
    if (system.clouds.includes(ring) !== on) {
      const clouds = on ? [...system.clouds, ring] : system.clouds.filter((each) => each !== ring);
      this.set({ ...this.get(), system: { ...system, clouds } });
    }
  }

  setPoint(point: Vec3): void {
    this.set({ ...this.get(), point });
  }
}
