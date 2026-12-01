import {useCallback, useEffect, useRef, useState} from "react";
import {calculationLabel, describeRun, type Electrons, electronsFor, spinChoices, spinOf} from "../layout/calculation";
import type {CalculationModel} from "../models/CalculationModel";
import {ORBITAL_KINDS, type OrbitalKind, type OrbitalScope} from "../models/OrbitalModel";
import {useObservable} from "../models/observable";
import type {SessionState} from "../session/messages";
import {useSessionContext} from "../session/SessionContext";

/** Dropdown text values for the calculation scope. */
const EACH = "each";
const ONE = "one:";

/** Encodes a scope as dropdown text. */
function valueOf(scope: OrbitalScope): string {
  return scope.kind === "all" ? "" : scope.kind === "each" ? EACH : `${ONE}${scope.atom}`;
}

/** Decodes dropdown text into a scope. */
function scopeOf(value: string): OrbitalScope {
  return value === "" ? { kind: "all" } : value === EACH ? { kind: "each" } : { kind: "one", atom: value.slice(ONE.length) };
}

export interface CalculationMenuProps {
  calculation: CalculationModel;
  /** Null if there is no session. */
  state: SessionState | null;
  enabled: boolean;
}

/** Hartree-Fock method etc. */
export function CalculationMenu({ calculation, state, enabled }: CalculationMenuProps) {
  const { kind, scope, spins } = useObservable(calculation);
  const { lastCalculation, requestElectrons, resetCalculations } = useSessionContext();
  const [open, setOpen] = useState(false);
  const [electrons, setElectrons] = useState<Electrons | null>(null);
  const root = useRef<HTMLDivElement>(null);
  const close = useCallback(() => setOpen(false), []);
  const version = state?.version;

  useEffect(() => {
    if (!open) {
      return;
    }

    const away = (event: PointerEvent) => {
      if (!root.current?.contains(event.target as Node)) {
        close();
      }
    };
    const escape = (event: KeyboardEvent) => {
      if (event.key === "Escape") {
        close();
      }
    };
    document.addEventListener("pointerdown", away);
    document.addEventListener("keydown", escape);
    return () => {
      document.removeEventListener("pointerdown", away);
      document.removeEventListener("keydown", escape);
    };
  }, [open, close]);

  // allowed spins depend on the electron count, which changes with edits, so it is fetched while the menu is open
  useEffect(() => {
    if (!open || version === undefined) {
      return;
    }
    let current = true;
    void requestElectrons().then((answer) => {
      if (current) {
        setElectrons(answer);
      }
    });
    return () => {
      current = false;
    };
  }, [open, version, requestElectrons]);

  const fragments = state?.fragments ?? [];
  const nameOf = (atom: string) => {
    const found = fragments.find((each) => each.atoms[0] === atom);
    return found ? found.formula.molecular : null;
  };
  const known = electronsFor(scope, electrons);
  const choices = spinChoices(known, kind);
  const spin = spinOf(spins, scope);
  const label = calculationLabel(kind);
  const tailored = scope.kind === "each";
  // name a single-molecule calculation so it is not mistaken for the whole session
  const lastOf = lastCalculation?.fragment ? nameOf(lastCalculation.fragment) : null;

  const recalculate = async () => {
    close();
    if (await resetCalculations()) {
      calculation.recalculate();
    }
  };

  return (
    <div className="calculation" ref={root}>
      <button
        type="button"
        className="tool"
        disabled={!enabled}
        aria-haspopup="true"
        aria-expanded={open}
        title="What the electrons are calculated with: of what, by which kind of Hartree-Fock, and at what spin. Charges, orbitals, surfaces and slices all use it"
        onClick={() => setOpen(!open)}
      >
        {label}
      </button>
      {open && (
        <div className="calculation-menu" role="dialog" aria-label="Calculation">
          <dl className="properties">
            <dt>Of</dt>
            <dd>
              <select value={valueOf(scope)} aria-label="What is calculated" onChange={(event) => calculation.scopeTo(scopeOf(event.target.value))}>
                <option value="">All molecules together</option>
                {fragments.length > 1 && (
                  <option value={EACH} title="The orbitals of each molecule on its own, which the Orbitals tab shows; everything else is of the whole session">
                    Each molecule
                  </option>
                )}
                {fragments.map((each, i) => (
                  <option key={each.key} value={`${ONE}${each.atoms[0] ?? ""}`}>
                    {`${i + 1}. ${each.name} (${each.formula.molecular})`}
                  </option>
                ))}
              </select>
            </dd>
            <dt>Method</dt>
            <dd>
              <select value={kind} aria-label="The kind of Hartree-Fock calculation" onChange={(event) => calculation.kindTo(event.target.value as OrbitalKind)}>
                {ORBITAL_KINDS.map(({ value, label: name, title }) => (
                  <option key={value} value={value} title={title}>
                    {name}
                  </option>
                ))}
              </select>
            </dd>
            <dt>Spin</dt>
            <dd>
              {tailored ? (
                <span className="legend-note">Each at its own spin: choose a molecule above to set it</span>
              ) : (
                <>
                  <select
                    value={spin === null ? "" : String(spin)}
                    aria-label="The spin multiplicity"
                    onChange={(event) => calculation.spinTo(scope, event.target.value === "" ? null : Number(event.target.value))}
                  >
                    <option value="" title="The lowest the electrons allow: a singlet where they pair up, otherwise a doublet">
                      Automatic
                    </option>
                    {choices.map((choice) => (
                      <option key={choice.multiplicity} value={String(choice.multiplicity)} disabled={choice.disabled} title={choice.reason ?? undefined}>
                        {choice.label}
                      </option>
                    ))}
                  </select>
                  {known !== null && <span className="unit"> {known} electrons</span>}
                </>
              )}
            </dd>
            <dt>Basis</dt>
            <dd className="legend-note">CEP-31G with core potentials</dd>
          </dl>
          <div className="calculation-last" role="status">
            {lastCalculation ? `Last${lastOf ? ` (${lastOf})` : ""}: ${describeRun(lastCalculation)}` : "Nothing calculated yet"}
          </div>
          <div className="calculation-actions">
            <button type="button" className="tool" disabled={state === null} title="Forget what has been calculated and calculate it all again" onClick={() => void recalculate()}>
              Recalculate
            </button>
          </div>
        </div>
      )}
    </div>
  );
}
