import type {GeometryFinding, GeometryResult, SessionState} from "../session/messages";

/** Describes a finding in one line, naming atoms with `label`. */
export function describeFinding(finding: GeometryFinding, label: (id: string) => string): string {
  const atoms = finding.atoms.map(label);
  switch (finding.kind) {
    case "bond":
      return `Bond ${atoms.join("–")}  ${finding.actual.toFixed(3)} Å, ideal ${finding.ideal.toFixed(3)} Å`;
    case "angle":
      return `Angle ${atoms.join("–")}  ${finding.actual.toFixed(1)}°, ideal ${finding.ideal.toFixed(1)}°`;
    default:
      return `Clash ${atoms.join("…")}  ${finding.actual.toFixed(2)} Å, contact ${finding.ideal.toFixed(2)} Å`;
  }
}

/** Summarises strain as a figure and verdict; `atoms` restricts it to a part, otherwise the whole molecule. */
export function describeStrain(state: SessionState, geometry: GeometryResult | null, atoms?: ReadonlySet<string>): string {
  if (!geometry) {
    return "not examined yet";
  }
  if (geometry.status === "failed" || geometry.strain === null) {
    return "unavailable";
  }

  const wait = isCurrent(geometry, state) ? "" : " (updating…)";
  const strain = atoms
    ? Math.sqrt(geometry.atom_strain.filter((share) => atoms.has(share.id)).reduce((sum, share) => sum + share.strain * share.strain, 0))
    : geometry.strain;
  const strained = atoms ? geometry.findings.some((finding) => finding.atoms.every((id) => atoms.has(id))) : geometry.findings.length > 0;
  return `${strain.toFixed(2)} · ${strained ? "strained" : "happy"}${wait}`;
}

/** Whether a result describes the session as it is now. */
export function isCurrent(geometry: GeometryResult | null, state: SessionState | null): boolean {
  return geometry !== null && state !== null && geometry.session_id === state.session_id && geometry.version === state.version;
}
