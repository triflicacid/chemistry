/** How shiny the atoms and bonds are drawn. */
export type Finish = "matte" | "glossy";

export const FINISHES: readonly Finish[] = ["matte", "glossy"];

/** How rough a surface with a finish is, from 0 for a mirror to 1 for chalk. */
export function roughnessOf(finish: Finish): number {
  return finish === "glossy" ? 0.15 : 0.5;
}

/** Returns `value` if it is a finish, otherwise the default. */
export function asFinish(value: unknown): Finish {
  return FINISHES.find((finish) => finish === value) ?? "matte";
}
