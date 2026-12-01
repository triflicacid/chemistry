import type {OrbitalSliceKind} from "../layout/orbitals";
import type {SliceAxis} from "../layout/slice";
import {Observable} from "./observable";

const PROPERTIES_KEY = "studio.properties";

/** What the atoms are coloured by. */
export type ColourBy = "element" | "charge";

const COLOURINGS: readonly ColourBy[] = ["element", "charge"];

/** Source of partial charges: the Hartree-Fock calculation, or formal charges. */
export type ChargeModel = "calculated" | "formal";

/** The ways of assigning partial charges, in the order they are offered. */
export const CHARGE_MODELS: readonly { value: ChargeModel; label: string; title: string }[] = [
  { value: "calculated", label: "Hartree-Fock", title: "Mulliken charges from the calculation the Calculation menu chooses" },
  { value: "formal", label: "Formal charges", title: "Each atom's formal charge, with no calculation, so instantly" },
];

/** Narrows to a valid charge model, defaulting to calculated. */
export function asChargeModel(value: unknown): ChargeModel {
  return value === "formal" ? "formal" : "calculated";
}

/** Narrows to a valid colouring, defaulting to element. */
export function asColourBy(value: unknown): ColourBy {
  return COLOURINGS.find((colouring) => colouring === value) ?? "element";
}

export const MIN_FORCE_SCALE = 0.25;
export const MAX_FORCE_SCALE = 3;

/** Clamps a multiple of the usual arrow length and rounds it to the hundredth. */
export function clampForceScale(scale: number): number {
  return Number.isFinite(scale) ? Math.round(Math.min(MAX_FORCE_SCALE, Math.max(MIN_FORCE_SCALE, scale)) * 100) / 100 : 1;
}

/** What is drawn as a surface; the "Map" kinds colour the density by HOMO, LUMO, frontier or concentration contribution. */
export type SurfaceKind = "none" | "density" | "esp" | "spin" | "intermolecular" | "deformation" | "nci" | "homoMap" | "lumoMap" | "frontierMap" | "concentrationMap" | "elf";

/** How the electron localisation function is shown: a surface at a level, or its basins (all, lone pairs, or bonds). */
export type ElfDisplay = "level" | "pairs" | "lone" | "bonds";

/** Narrows to a valid ELF display, defaulting to level. */
export function asElfDisplay(value: unknown): ElfDisplay {
  return value === "pairs" || value === "lone" || value === "bonds" ? value : "level";
}

/** How the density change on bonding is shown: gain/loss surfaces, or a range on the density surface. */
export type DeformationDisplay = "levels" | "range";

/** Narrows to a valid deformation display, defaulting to levels. */
export function asDeformationDisplay(value: unknown): DeformationDisplay {
  return value === "range" ? "range" : "levels";
}

/** What colours a plain density surface: nothing, or the nearest atom's element. */
export type DensityColour = "single" | "element";

/** Narrows to a valid density colour, defaulting to single. */
export function asDensityColour(value: unknown): DensityColour {
  return value === "element" ? "element" : "single";
}

/** What a slice plane shows; "none" draws no plane. */
export type SliceField = "none" | "density" | "spin" | "intermolecular" | "deformation" | "elf" | "laplacian" | "potential" | "homoMap" | "lumoMap" | OrbitalSliceKind;

const SLICE_FIELDS: readonly SliceField[] = ["none", "density", "spin", "intermolecular", "deformation", "elf", "laplacian", "potential", "homoMap", "lumoMap", "homo", "lumo", "frontier"];
const SLICE_AXES: readonly SliceAxis[] = ["x", "y", "z"];

/** Narrows to a valid slice field, defaulting to none. */
export function asSliceField(value: unknown): SliceField {
  return SLICE_FIELDS.find((field) => field === value) ?? "none";
}

/** Narrows to a valid slice axis, defaulting to z. */
export function asSliceAxis(value: unknown): SliceAxis {
  return SLICE_AXES.find((axis) => axis === value) ?? "z";
}

export const MIN_SURFACE_ISOVALUE = 0.001;
export const MAX_SURFACE_ISOVALUE = 0.02;
/** Highest density for surfaces coloured by another field, low enough to show lone pairs and bonds. */
export const MAX_MAPPED_ISOVALUE = 0.1;
export const DEFAULT_SURFACE_ISOVALUE = 0.004;
export const MIN_NCI_LEVEL = 0.1;
export const MAX_NCI_LEVEL = 2;
export const DEFAULT_NCI_LEVEL = 0.5;
export const MIN_ELF_LEVEL = 0.5;
export const MAX_ELF_LEVEL = 0.95;
export const DEFAULT_ELF_LEVEL = 0.8;
export const MIN_SURFACE_OPACITY = 0.3;
export const DEFAULT_SURFACE_OPACITY = 0.9;

/** Highest density, in electrons/bohr³, for the surface kind; mapped surfaces go higher to show lone pairs and bonds. */
export function maxSurfaceIsovalue(kind: SurfaceKind, deformation: DeformationDisplay = "levels"): number {
  return kind === "concentrationMap" || (kind === "deformation" && deformation === "range") ? MAX_MAPPED_ISOVALUE : MAX_SURFACE_ISOVALUE;
}

/** Rounds an electron density (electrons/bohr³) to the thousandth and clamps it to the surface range. */
export function clampSurfaceIsovalue(isovalue: number, most: number = MAX_SURFACE_ISOVALUE): number {
  return Number.isFinite(isovalue) ? Math.round(Math.min(most, Math.max(MIN_SURFACE_ISOVALUE, isovalue)) * 1000) / 1000 : DEFAULT_SURFACE_ISOVALUE;
}

/** Rounds a reduced density gradient (unitless) to the hundredth. */
export function clampNciLevel(level: number): number {
  return Number.isFinite(level) ? Math.round(Math.min(MAX_NCI_LEVEL, Math.max(MIN_NCI_LEVEL, level)) * 100) / 100 : DEFAULT_NCI_LEVEL;
}

/** Rounds an electron localisation function level (0 to 1) to the hundredth. */
export function clampElfLevel(level: number): number {
  return Number.isFinite(level) ? Math.round(Math.min(MAX_ELF_LEVEL, Math.max(MIN_ELF_LEVEL, level)) * 100) / 100 : DEFAULT_ELF_LEVEL;
}

/** Rounds to the hundredth and clamps to the surface opacity range. */
export function clampSurfaceOpacity(opacity: number): number {
  return Number.isFinite(opacity) ? Math.round(Math.min(1, Math.max(MIN_SURFACE_OPACITY, opacity)) * 100) / 100 : DEFAULT_SURFACE_OPACITY;
}

export const MIN_POLAR_THRESHOLD = 0.05;
export const MAX_POLAR_THRESHOLD = 0.6;
export const DEFAULT_POLAR_THRESHOLD = 0.2;

/** Rounds a charge threshold (elementary charges) to the hundredth and clamps it. */
export function clampPolarThreshold(threshold: number): number {
  return Number.isFinite(threshold)
    ? Math.round(Math.min(MAX_POLAR_THRESHOLD, Math.max(MIN_POLAR_THRESHOLD, threshold)) * 100) / 100
    : DEFAULT_POLAR_THRESHOLD;
}

export interface PropertiesState {
  colourBy: ColourBy;
  /** Matters while the atoms are coloured by charge. */
  chargeModel: ChargeModel;
  /** Whether atoms with a partial charge far enough from zero are labelled δ+ or δ−. */
  polarLabels: boolean;
  /** Minimum absolute partial charge, in elementary charges, for a label. */
  polarThreshold: number;
  /** Whether the force the other molecules put on each atom is drawn as an arrow. */
  forceArrows: boolean;
  /** A multiple of the usual arrow length. */
  forceScale: number;
  /** Whether the total force and torque on each molecule are drawn too. */
  netForces: boolean;
  surface: SurfaceKind;
  /** What colours the density surface when it is not coloured by the potential. */
  densityColour: DensityColour;
  deformationDisplay: DeformationDisplay;
  elfDisplay: ElfDisplay;
  sliceField: SliceField;
  /** The axis the slice plane is at right angles to. */
  sliceAxis: SliceAxis;
  /** Fraction of the field's extent along the axis, 0 to 1. */
  slicePosition: number;
  /** Whether lines of constant value are drawn across the plane. */
  sliceContours: boolean;
  /** The density the surface is at, in electrons/bohr³. */
  surfaceIsovalue: number;
  /** Reduced density gradient (unitless) of the contact surfaces. */
  nciLevel: number;
  /** Electron localisation function level of its surface, 0 to 1. */
  elfLevel: number;
  surfaceOpacity: number;
  /** Whether the Properties section is open. */
  open: boolean;
  /** Which groups of settings are unfolded. */
  expanded: Expanded;
}

/** The foldable groups of settings in the Properties section. */
export type PropertyGroup = "atoms" | "forces" | "surface" | "slice";

export type Expanded = Record<PropertyGroup, boolean>;

/**
 * Which calculated properties are shown on the molecule. Display settings persist, but not whether colouring by charge, force arrows
 * or surfaces are on, since each starts a calculation that must not begin by itself on a reload.
 */
export class PropertiesModel extends Observable<PropertiesState> {
  constructor() {
    super(PropertiesModel.read());
  }

  colourWith(colourBy: ColourBy): void {
    if (this.get().colourBy !== colourBy) {
      this.change({ ...this.get(), colourBy });
    }
  }

  chargeWith(chargeModel: ChargeModel): void {
    if (this.get().chargeModel !== chargeModel) {
      this.change({ ...this.get(), chargeModel });
    }
  }

  labelPolarity(polarLabels: boolean): void {
    if (this.get().polarLabels !== polarLabels) {
      this.change({ ...this.get(), polarLabels });
    }
  }

  thresholdTo(threshold: number): void {
    const polarThreshold = clampPolarThreshold(threshold);
    if (this.get().polarThreshold !== polarThreshold) {
      this.change({ ...this.get(), polarThreshold });
    }
  }

  forcesTo(forceArrows: boolean): void {
    if (this.get().forceArrows !== forceArrows) {
      this.change({ ...this.get(), forceArrows });
    }
  }

  forceScaleTo(scale: number): void {
    const forceScale = clampForceScale(scale);
    if (this.get().forceScale !== forceScale) {
      this.change({ ...this.get(), forceScale });
    }
  }

  netForcesTo(netForces: boolean): void {
    if (this.get().netForces !== netForces) {
      this.change({ ...this.get(), netForces });
    }
  }

  surfaceTo(surface: SurfaceKind): void {
    if (this.get().surface !== surface) {
      // clamp a level the new surface cannot reach
      this.change({ ...this.get(), surface, surfaceIsovalue: clampSurfaceIsovalue(this.get().surfaceIsovalue, maxSurfaceIsovalue(surface, this.get().deformationDisplay)) });
    }
  }

  elfDisplayTo(elfDisplay: ElfDisplay): void {
    if (this.get().elfDisplay !== elfDisplay) {
      this.change({ ...this.get(), elfDisplay });
    }
  }

  deformationDisplayTo(deformationDisplay: DeformationDisplay): void {
    if (this.get().deformationDisplay !== deformationDisplay) {
      // clamp a level the gain/loss surfaces cannot reach
      this.change({ ...this.get(), deformationDisplay, surfaceIsovalue: clampSurfaceIsovalue(this.get().surfaceIsovalue, maxSurfaceIsovalue(this.get().surface, deformationDisplay)) });
    }
  }

  densityColourTo(densityColour: DensityColour): void {
    if (this.get().densityColour !== densityColour) {
      this.change({ ...this.get(), densityColour });
    }
  }

  sliceFieldTo(sliceField: SliceField): void {
    if (this.get().sliceField !== sliceField) {
      this.change({ ...this.get(), sliceField });
    }
  }

  sliceAxisTo(sliceAxis: SliceAxis): void {
    if (this.get().sliceAxis !== sliceAxis) {
      this.change({ ...this.get(), sliceAxis });
    }
  }

  /** Sets the plane position as a fraction of the field's extent, 0 to 1. */
  slicePositionTo(position: number): void {
    const slicePosition = Number.isFinite(position) ? Math.round(Math.min(1, Math.max(0, position)) * 100) / 100 : 0.5;
    if (this.get().slicePosition !== slicePosition) {
      this.change({ ...this.get(), slicePosition });
    }
  }

  sliceContoursTo(sliceContours: boolean): void {
    if (this.get().sliceContours !== sliceContours) {
      this.change({ ...this.get(), sliceContours });
    }
  }

  /** Sets the density the surface is at, in electrons/bohr³. */
  surfaceIsovalueTo(isovalue: number): void {
    const surfaceIsovalue = clampSurfaceIsovalue(isovalue, maxSurfaceIsovalue(this.get().surface, this.get().deformationDisplay));
    if (this.get().surfaceIsovalue !== surfaceIsovalue) {
      this.change({ ...this.get(), surfaceIsovalue });
    }
  }

  nciLevelTo(level: number): void {
    const nciLevel = clampNciLevel(level);
    if (this.get().nciLevel !== nciLevel) {
      this.change({ ...this.get(), nciLevel });
    }
  }

  elfLevelTo(level: number): void {
    const elfLevel = clampElfLevel(level);
    if (this.get().elfLevel !== elfLevel) {
      this.change({ ...this.get(), elfLevel });
    }
  }

  surfaceOpacityTo(opacity: number): void {
    const surfaceOpacity = clampSurfaceOpacity(opacity);
    if (this.get().surfaceOpacity !== surfaceOpacity) {
      this.change({ ...this.get(), surfaceOpacity });
    }
  }

  expandTo(group: PropertyGroup, open: boolean): void {
    if (this.get().expanded[group] !== open) {
      this.change({ ...this.get(), expanded: { ...this.get().expanded, [group]: open } });
    }
  }

  openTo(open: boolean): void {
    if (this.get().open !== open) {
      this.change({ ...this.get(), open });
    }
  }

  private change(state: PropertiesState): void {
    this.set(state);
    try {
      localStorage.setItem(PROPERTIES_KEY, JSON.stringify(state));
    } catch {
      // a browser that refuses storage still gets the settings, just not remembered ones
    }
  }

  private static read(): PropertiesState {
    const defaults: PropertiesState = { colourBy: "element", chargeModel: "calculated", polarLabels: false, polarThreshold: DEFAULT_POLAR_THRESHOLD, forceArrows: false, forceScale: 1, netForces: true, surface: "none", densityColour: "single", deformationDisplay: "levels", elfDisplay: "level", sliceField: "none", sliceAxis: "z", slicePosition: 0.5, sliceContours: true, surfaceIsovalue: DEFAULT_SURFACE_ISOVALUE, nciLevel: DEFAULT_NCI_LEVEL, elfLevel: DEFAULT_ELF_LEVEL, surfaceOpacity: DEFAULT_SURFACE_OPACITY, open: false, expanded: { atoms: false, forces: false, surface: false, slice: false } };
    let stored: unknown;
    try {
      stored = JSON.parse(localStorage.getItem(PROPERTIES_KEY) ?? "null");
    } catch {
      return defaults;
    }

    const held = stored as Partial<PropertiesState> | null;
    if (!held || typeof held !== "object") {
      return defaults;
    }
    return {
      colourBy: defaults.colourBy,
      chargeModel: asChargeModel(held.chargeModel),
      polarLabels: typeof held.polarLabels === "boolean" ? held.polarLabels : defaults.polarLabels,
      forceArrows: defaults.forceArrows,
      forceScale: typeof held.forceScale === "number" ? clampForceScale(held.forceScale) : defaults.forceScale,
      netForces: typeof held.netForces === "boolean" ? held.netForces : defaults.netForces,
      polarThreshold: typeof held.polarThreshold === "number" ? clampPolarThreshold(held.polarThreshold) : defaults.polarThreshold,
      surface: defaults.surface,
      densityColour: asDensityColour(held.densityColour),
      deformationDisplay: asDeformationDisplay(held.deformationDisplay),
      elfDisplay: asElfDisplay(held.elfDisplay),
      sliceField: defaults.sliceField,
      sliceAxis: asSliceAxis(held.sliceAxis),
      slicePosition: typeof held.slicePosition === "number" && held.slicePosition >= 0 && held.slicePosition <= 1 ? held.slicePosition : defaults.slicePosition,
      sliceContours: typeof held.sliceContours === "boolean" ? held.sliceContours : defaults.sliceContours,
      surfaceIsovalue: typeof held.surfaceIsovalue === "number" ? clampSurfaceIsovalue(held.surfaceIsovalue) : defaults.surfaceIsovalue,
      nciLevel: typeof held.nciLevel === "number" ? clampNciLevel(held.nciLevel) : defaults.nciLevel,
      elfLevel: typeof held.elfLevel === "number" ? clampElfLevel(held.elfLevel) : defaults.elfLevel,
      surfaceOpacity: typeof held.surfaceOpacity === "number" ? clampSurfaceOpacity(held.surfaceOpacity) : defaults.surfaceOpacity,
      expanded: {
        atoms: held.expanded?.atoms === true,
        forces: held.expanded?.forces === true,
        surface: held.expanded?.surface === true,
        slice: held.expanded?.slice === true,
      },
      open: typeof held.open === "boolean" ? held.open : defaults.open,
    };
  }
}
