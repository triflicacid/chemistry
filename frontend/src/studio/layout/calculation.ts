import type {OrbitalKind, OrbitalScope} from "../models/OrbitalModel";

/** Spin multiplicity by spin key (see `spinKey`); absent means the lowest. */
export type Spins = Readonly<Record<string, number>>;

/** Spin multiplicity names, singlet first. */
const NAMES = ["singlet", "doublet", "triplet", "quartet", "quintet", "sextet", "septet"];

/** The highest multiplicity offered (a septet). */
export const MOST_MULTIPLICITY = NAMES.length;

/** The name of a multiplicity, such as "triplet". */
export function spinName(multiplicity: number): string {
  return NAMES[multiplicity - 1] ?? `${multiplicity}-fold`;
}

/** The key a scope's spin is stored under: the molecule's atom, or "" for the whole session. */
export function spinKey(scope: OrbitalScope): string {
  return scope.kind === "one" ? scope.atom : "";
}

export function fragmentOf(scope: OrbitalScope): string | null {
  return scope.kind === "one" ? scope.atom : null;
}

/** The chosen multiplicity for a scope, or null for the lowest the electron count allows. */
export function spinOf(spins: Spins, scope: OrbitalScope): number | null {
  return spins[spinKey(scope)] ?? null;
}

/** A selectable spin and whether it is allowed. */
export interface SpinChoice {
  multiplicity: number;
  /** Such as "Triplet (2 unpaired)". */
  label: string;
  disabled: boolean;
  /** Null if allowed. */
  reason: string | null;
}

/**
 * Every spin from singlet to septet, lowest first.
 *
 * @param electrons null if not yet known, in which case no spin is ruled out by count
 */
export function spinChoices(electrons: number | null, kind: OrbitalKind): SpinChoice[] {
  return NAMES.map((name, at) => {
    const multiplicity = at + 1;
    const unpaired = multiplicity - 1;
    const label = `${name[0]?.toUpperCase()}${name.slice(1)}${unpaired > 0 ? ` (${unpaired} unpaired)` : ""}`;
    let reason: string | null = null;
    if (kind === "rhf" && multiplicity !== 1) {
      reason = "Closed-shell Hartree-Fock can only be a singlet";
    } else if (electrons !== null && multiplicity > electrons + 1) {
      reason = `There are only ${electrons} electrons`;
    } else if (electrons !== null && unpaired % 2 !== electrons % 2) {
      reason = `${electrons} electrons cannot have ${unpaired} unpaired: it needs ${electrons % 2 === 0 ? "an even" : "an odd"} number`;
    }
    return { multiplicity, label, disabled: reason !== null, reason };
  });
}

/** Menu button label, naming the kind unless it is the automatic one, such as "Calculation · ROHF". */
export function calculationLabel(kind: OrbitalKind): string {
  return kind === "mulliken" ? "Calculation" : `Calculation · ${kind.toUpperCase()}`;
}

/** A canonical string for the spins, equal whenever the spins are. */
export function spinsKey(spins: Spins): string {
  return Object.keys(spins)
    .sort()
    .map((key) => `${key}=${spins[key]}`)
    .join(",");
}

/** The server's charge model name. */
export function chargeModelFor(charges: "calculated" | "formal", kind: OrbitalKind): string {
  return charges === "formal" ? "formal" : kind;
}

/** Electron counts for the session and each molecule. */
export interface Electrons {
  total: number;
  molecules: readonly { atom: string; electrons: number }[];
}

/** The scope's electron count, or null if unknown or the scope is "each" (no single number). */
export function electronsFor(scope: OrbitalScope, electrons: Electrons | null): number | null {
  if (electrons === null || scope.kind === "each") {
    return null;
  }
  return scope.kind === "all" ? electrons.total : (electrons.molecules.find((each) => each.atom === scope.atom)?.electrons ?? null);
}

/** A completed calculation as reported by the server. */
export interface RunSummary {
  model: string;
  multiplicity: number;
  iterations: number;
  elapsed_ms: number;
}

/** One-line summary, such as "UHF · triplet · 14 iterations · 0.4 s". */
export function describeRun(run: RunSummary): string {
  const seconds = run.elapsed_ms < 100 ? `${run.elapsed_ms} ms` : `${(run.elapsed_ms / 1000).toFixed(1)} s`;
  return [run.model.toUpperCase(), spinName(run.multiplicity), `${run.iterations} ${run.iterations === 1 ? "iteration" : "iterations"}`, seconds].join(" · ");
}
