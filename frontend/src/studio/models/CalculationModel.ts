import {spinKey, type Spins} from "../layout/calculation";
import {Observable} from "./observable";
import {ALL, ORBITAL_KINDS, type OrbitalKind, type OrbitalScope, sameScope} from "./OrbitalModel";

const CALCULATION_KEY = "studio.calculation";

export interface CalculationState {
  kind: OrbitalKind;
  scope: OrbitalScope;
  spins: Spins;
  /** Incremented on each recalculation request. */
  run: number;
}

/** How the session is calculated; only the kind persists across visits. */
export class CalculationModel extends Observable<CalculationState> {
  constructor(kind: OrbitalKind = CalculationModel.read()) {
    super({ kind, scope: ALL, spins: {}, run: 0 });
  }

  /** Sets the kind; switching to closed-shell drops non-singlet spins. */
  kindTo(kind: OrbitalKind): void {
    const state = this.get();
    if (state.kind === kind) {
      return;
    }

    const spins = kind === "rhf" ? Object.fromEntries(Object.entries(state.spins).filter(([, multiplicity]) => multiplicity === 1)) : state.spins;
    this.set({ ...state, kind, spins });
    try {
      localStorage.setItem(CALCULATION_KEY, JSON.stringify({ kind }));
    } catch {
      // storage may be unavailable; the setting still applies for this visit
    }
  }

  scopeTo(scope: OrbitalScope): void {
    if (!sameScope(this.get().scope, scope)) {
      this.set({ ...this.get(), scope });
    }
  }

  /** Sets the spin for a scope; null `multiplicity` means the lowest the electron count allows, and `each` scopes are ignored. */
  spinTo(scope: OrbitalScope, multiplicity: number | null): void {
    if (scope.kind === "each") {
      return;
    }

    const state = this.get();
    const key = spinKey(scope);
    if ((state.spins[key] ?? null) === multiplicity) {
      return;
    }
    const spins = { ...state.spins };
    if (multiplicity === null) {
      delete spins[key];
    } else {
      spins[key] = multiplicity;
    }
    this.set({ ...state, spins });
  }

  /** Requests a fresh calculation. */
  recalculate(): void {
    this.set({ ...this.get(), run: this.get().run + 1 });
  }

  private static read(): OrbitalKind {
    try {
      const stored = JSON.parse(localStorage.getItem(CALCULATION_KEY) ?? "null") as { kind?: unknown } | null;
      return ORBITAL_KINDS.find((each) => each.value === stored?.kind)?.value ?? "mulliken";
    } catch {
      return "mulliken";
    }
  }
}
