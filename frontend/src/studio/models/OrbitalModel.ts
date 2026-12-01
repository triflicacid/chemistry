import {Observable} from "./observable";

export const MIN_ISOVALUE = 0.005;
export const MAX_ISOVALUE = 0.2;
export const DEFAULT_ISOVALUE = 0.04;
export const DEFAULT_OPACITY = 0.65;

/** The least and most share of an orbital a surface can be chosen to hold, as a percentage. */
export const MIN_SHARE = 50;
export const MAX_SHARE = 99;
export const DEFAULT_SHARE = 90;

/** The most orbitals of one set drawn at once. */
export const MAX_SHOWN = 12;

/** How many orbitals can be drawn at once; null means every one, up to {@link MAX_SHOWN}. */
export const COUNTS: readonly (number | null)[] = [1, 2, 3, 4, 6, 8, null];

/** A kind of Hartree-Fock calculation as the server names it; `mulliken` leaves the choice to the server. */
export type OrbitalKind = "mulliken" | "rhf" | "uhf" | "rohf";

/** The kinds of calculation, in the order they are offered. */
export const ORBITAL_KINDS: readonly { value: OrbitalKind; label: string; title: string }[] = [
  { value: "mulliken", label: "Hartree-Fock (automatic)", title: "Closed-shell where the electrons pair up, otherwise unrestricted as a doublet" },
  { value: "rhf", label: "Hartree-Fock (RHF)", title: "Closed-shell restricted Hartree-Fock: one set of orbitals, two electrons in each filled one. Needs an even number of electrons" },
  { value: "uhf", label: "Hartree-Fock (UHF)", title: "Unrestricted Hartree-Fock: a set of orbitals for each spin, as a singlet if the electrons pair up and otherwise a doublet" },
  { value: "rohf", label: "Hartree-Fock (ROHF)", title: "Restricted open-shell Hartree-Fock: one set of orbitals, with one electron in the singly occupied ones" },
];

/** What the orbitals are of: the whole session as one molecule, each molecule separately, or one molecule. */
export type OrbitalScope = { kind: "all" } | { kind: "each" } | { kind: "one"; atom: string };

/** The whole session as one molecule. */
export const ALL: OrbitalScope = { kind: "all" };

export interface OrbitalChoice {
  /** The set of orbitals: the one both spins share, or one spin's. */
  spin: "restricted" | "alpha" | "beta";
  /** Distance above the highest occupied orbital: 0 for it, 1 for the next, -1 for the one below. */
  offset: number;
  /** Whether this is the frontier of every set (HOMO and below, LUMO and above, as many each as the count); spin and offset are then unused. */
  frontier?: boolean;
}

/** What colours an orbital's surfaces. */
export type OrbitalColouring = "phase" | "character" | "type" | "class" | "energy";

export interface OrbitalState {
  /** Null if none is shown. */
  selected: OrbitalChoice | null;
  /** How many orbitals are drawn outward from the chosen one; null for every one on that side of the gap, up to {@link MAX_SHOWN}. */
  count: number | null;
  colouring: OrbitalColouring;
  /** The orbital value at the surface, in bohr^-3/2; surfaces are drawn at plus and minus this. */
  isovalue: number;
  /** From nearly clear to solid. */
  opacity: number;
  display: OrbitalDisplay;
  /** How the level of an amplitude surface is chosen; probability surfaces are always chosen by share. */
  levelBy: LevelBy;
  /** The percentage of the orbital the surface holds, where chosen by share. */
  share: number;
  combine: OrbitalCombine;
  style: OrbitalStyle;
  /** Index among the drawn orbitals of the one the slice plane takes, where shown one at a time. */
  sliceOrbital: number;
}

/** Rounds to the thousandth and clamps to the supported isovalue range. */
export function clampIsovalue(isovalue: number): number {
  return Number.isFinite(isovalue) ? Math.round(Math.min(MAX_ISOVALUE, Math.max(MIN_ISOVALUE, isovalue)) * 1000) / 1000 : DEFAULT_ISOVALUE;
}

/** Rounds to the hundredth and clamps to 0.1 to 1. */
export function clampOpacity(opacity: number): number {
  return Number.isFinite(opacity) ? Math.round(Math.min(1, Math.max(0.1, opacity)) * 100) / 100 : DEFAULT_OPACITY;
}

/** Whether two orbitals are the same place in the same set. */
export function sameOrbital(first: OrbitalChoice | null, second: OrbitalChoice | null): boolean {
  return (
    first === second ||
    (first !== null && second !== null && Boolean(first.frontier) === Boolean(second.frontier) && (first.frontier === true || (first.spin === second.spin && first.offset === second.offset)))
  );
}

export function sameScope(first: OrbitalScope, second: OrbitalScope): boolean {
  return first.kind === second.kind && (first.kind !== "one" || first.atom === (second as { atom: string }).atom);
}

/** A surface shows the amplitude as positive and negative lobes, or the probability (squared amplitude) as nested shells holding half and then the chosen share. */
export type OrbitalDisplay = "amplitude" | "probability";

/** Several orbitals drawn at once: each as its own surface; summed into one probability drawn as shells; or merged into one surface wherever any reaches its level, coloured by the largest orbital there. */
export type OrbitalCombine = "separate" | "sum" | "union";

/** Solid skins, or outlines where the surfaces cross evenly spaced planes. */
export type OrbitalStyle = "solid" | "outline";

/** Whether a surface level is a value of the orbital or the share of it the surface holds. */
export type LevelBy = "isovalue" | "share";

/** Which orbital is drawn in the scene, and how; not persisted, since an orbital belongs to one structure. */
export class OrbitalModel extends Observable<OrbitalState> {
  constructor() {
    super({ selected: null, count: 1, colouring: "phase", isovalue: DEFAULT_ISOVALUE, opacity: DEFAULT_OPACITY, display: "amplitude", levelBy: "isovalue", share: DEFAULT_SHARE, combine: "separate", style: "solid", sliceOrbital: 0 });
  }

  select(selected: OrbitalChoice | null): void {
    if (!sameOrbital(this.get().selected, selected)) {
      this.set({ ...this.get(), selected });
    }
  }

  /** Chooses one orbital and resets the count to one, since counting outward would otherwise redraw mostly the same orbitals. */
  pick(selected: OrbitalChoice): void {
    const state = this.get();
    if (!sameOrbital(state.selected, selected) || state.count !== 1) {
      this.set({ ...state, selected, count: 1 });
    }
  }

  countTo(count: number | null): void {
    if (this.get().count !== count) {
      this.set({ ...this.get(), count });
    }
  }

  colouringTo(colouring: OrbitalColouring): void {
    if (this.get().colouring !== colouring) {
      this.set({ ...this.get(), colouring });
    }
  }

  isovalueTo(isovalue: number): void {
    const clamped = clampIsovalue(isovalue);
    if (this.get().isovalue !== clamped) {
      this.set({ ...this.get(), isovalue: clamped });
    }
  }

  displayTo(display: OrbitalDisplay): void {
    if (this.get().display !== display) {
      this.set({ ...this.get(), display });
    }
  }

  sliceOrbitalTo(sliceOrbital: number): void {
    if (this.get().sliceOrbital !== sliceOrbital) {
      this.set({ ...this.get(), sliceOrbital });
    }
  }

  styleTo(style: OrbitalStyle): void {
    if (this.get().style !== style) {
      this.set({ ...this.get(), style });
    }
  }

  combineTo(combine: OrbitalCombine): void {
    if (this.get().combine !== combine) {
      this.set({ ...this.get(), combine });
    }
  }

  levelByTo(levelBy: LevelBy): void {
    if (this.get().levelBy !== levelBy) {
      this.set({ ...this.get(), levelBy });
    }
  }

  /** Sets the share as a percentage, clamped to the range that can be drawn. */
  shareTo(share: number): void {
    const clamped = Number.isFinite(share) ? Math.round(Math.min(MAX_SHARE, Math.max(MIN_SHARE, share))) : DEFAULT_SHARE;
    if (this.get().share !== clamped) {
      this.set({ ...this.get(), share: clamped });
    }
  }

  /** Sets the isovalue and switches to choosing the level by isovalue. */
  pickIsovalue(isovalue: number): void {
    const clamped = clampIsovalue(isovalue);
    if (this.get().isovalue !== clamped || this.get().levelBy !== "isovalue") {
      this.set({ ...this.get(), isovalue: clamped, levelBy: "isovalue" });
    }
  }

  opacityTo(opacity: number): void {
    const clamped = clampOpacity(opacity);
    if (this.get().opacity !== clamped) {
      this.set({ ...this.get(), opacity: clamped });
    }
  }
}
