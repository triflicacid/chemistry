/** Colour of an all-sigma orbital. */
export const SIGMA_COLOUR = "#1baf7a";

/** Colour of an all-pi orbital. */
export const PI_COLOUR = "#eb6834";

/** Colour of an orbital whose character is undefined because the atoms are not flat enough. */
export const NEUTRAL_COLOUR = "#8a8f98";

/** Splits `#rrggbb` into red, green and blue, each 0 to 255. */
function channels(hex: string): [number, number, number] {
  return [1, 3, 5].map((at) => parseInt(hex.slice(at, at + 2), 16)) as [number, number, number];
}

/**
 * The `#rrggbb` colour of an orbital by character, blending sigma to pi.
 *
 * @param pi pi share from 0 to 1, or null if the atoms are not flat enough to tell
 */
export function characterColour(pi: number | null): string {
  if (pi === null) {
    return NEUTRAL_COLOUR;
  }

  const share = Math.min(1, Math.max(0, pi));
  const [from, to] = [channels(SIGMA_COLOUR), channels(PI_COLOUR)];
  return `#${from.map((channel, i) => Math.round(channel + ((to[i] as number) - channel) * share).toString(16).padStart(2, "0")).join("")}`;
}

/** Colour of the inner shell of a filled orbital, holding half of it. */
export const CORE_SHELL = "#d9480f";

/** Colour of the outer shell of a filled orbital, holding the requested share. */
export const OUTER_SHELL = "#fab005";

/** Colour of the positive lobe. */
export const POSITIVE_LOBE = "#2f6fe4";

/** Colour of the negative lobe. */
export const NEGATIVE_LOBE = "#e0453a";

/** Colour of the inner shell of empty orbitals, holding half of them. */
export const EMPTY_CORE_SHELL = "#0b7285";

/** Colour of the outer shell of empty orbitals, holding the requested share. */
export const EMPTY_OUTER_SHELL = "#66d9e8";

/** Filled-orbital colours at the HOMO and far below it. */
const FILLED_NEAR = "#d9480f";
const FILLED_FAR = "#ffd8a8";

/** Empty-orbital colours at the LUMO and far above it. */
const EMPTY_NEAR = "#0b7285";
const EMPTY_FAR = "#99e9f2";

/** Distance from the gap, in electronvolts, at which an energy colour is faintest. */
export const ENERGY_REACH_EV = 8;

/**
 * The `#rrggbb` colour of an orbital by energy: warm if filled, cool if empty, fading with distance from the gap.
 *
 * @param fromGapEv distance in electronvolts, below the HOMO if filled and above the LUMO if empty
 */
export function energyColour(occupied: boolean, fromGapEv: number): string {
  const [near, far] = occupied ? [channels(FILLED_NEAR), channels(FILLED_FAR)] : [channels(EMPTY_NEAR), channels(EMPTY_FAR)];
  const share = Math.min(1, Math.max(0, fromGapEv / ENERGY_REACH_EV));
  return `#${near.map((channel, i) => Math.round(channel + ((far[i] as number) - channel) * share).toString(16).padStart(2, "0")).join("")}`;
}

/** A CSS gradient keying the energy colours: pale orange far below the gap, vivid at the HOMO and LUMO, pale teal far above. */
export function energyGradient(): string {
  return `linear-gradient(to right, ${FILLED_FAR}, ${FILLED_NEAR} 48%, ${EMPTY_NEAR} 52%, ${EMPTY_FAR})`;
}

/** Colours of the first filled types from the HOMO down; warm so they are not mistaken for empty ones. */
const FILLED_TYPES: readonly string[] = ["#e8590c", "#f59f00", "#c2255c", "#862e9c", "#5c940d"];

/** Colours of the first empty types from the LUMO up; cool. */
const EMPTY_TYPES: readonly string[] = ["#1971c2", "#0ca678", "#7048e8", "#15aabf", "#364fc7"];

/** Hue range in degrees for types beyond the fixed colours. */
const FILLED_HUES: readonly [number, number] = [-35, 60];
const EMPTY_HUES: readonly [number, number] = [165, 280];

/** Fraction a spin-down colour is taken towards white, to tell the two spins of one type apart. */
const SPIN_DOWN_TINT = 0.5;

/** Colours of the HOMO, LUMO and the other filled and empty classes. */
const HOMO_CLASS = "#e8590c";
const LUMO_CLASS = "#1971c2";
const OTHER_FILLED_CLASS = "#f4b183";
const OTHER_EMPTY_CLASS = "#9cc9e8";

/** Colours an orbital by its place relative to the gap: each place, or its class. */
export type RoleColouring = "type" | "class";

/** Whether a colouring mode is by place relative to the gap. */
export function isRole(colouring: string): colouring is RoleColouring {
  return colouring === "type" || colouring === "class";
}

/**
 * Converts a hue to a strongly saturated `#rrggbb`.
 *
 * @param hue degrees, possibly negative or beyond a turn
 * @param lightness 0 to 1
 */
function fromHue(hue: number, lightness: number): string {
  const saturation = 0.68;
  const h = (((hue % 360) + 360) % 360) / 60;
  const chroma = (1 - Math.abs(2 * lightness - 1)) * saturation;
  const x = chroma * (1 - Math.abs((h % 2) - 1));
  const [r, g, b] = h < 1 ? [chroma, x, 0] : h < 2 ? [x, chroma, 0] : h < 3 ? [0, chroma, x] : h < 4 ? [0, x, chroma] : h < 5 ? [x, 0, chroma] : [chroma, 0, x];
  const m = lightness - chroma / 2;
  return `#${[r, g, b].map((channel) => Math.round((channel + m) * 255).toString(16).padStart(2, "0")).join("")}`;
}

/**
 * The colour of a type: from the palette if it has one, otherwise a hue picked from the range so that no two are alike.
 *
 * @param place distance from the gap, zero for the HOMO or LUMO
 */
function typeOf(place: number, palette: readonly string[], hues: readonly [number, number]): string {
  const given = palette[place];
  if (given !== undefined) {
    return given;
  }
  // the golden ratio spreads successive places across the range, and every other one is darker, so that neighbours do not look alike
  const spread = (place * 0.6180339887) % 1;
  return fromHue(hues[0] + spread * (hues[1] - hues[0]), place % 2 === 0 ? 0.42 : 0.58);
}

/** The colour, taken towards white for a spin-down (beta) orbital. */
function forSpin(colour: string, spin: string): string {
  if (spin !== "beta") {
    return colour;
  }
  return `#${channels(colour).map((channel) => Math.round(channel + (255 - channel) * SPIN_DOWN_TINT).toString(16).padStart(2, "0")).join("")}`;
}

/**
 * The `#rrggbb` colour of an orbital by type, its place relative to the gap: warm if filled and cool if empty, paler for spin-down.
 *
 * @param offset position relative to the HOMO: zero for the HOMO, one for the LUMO, minus one for the orbital below the HOMO
 */
export function typeColour(offset: number, spin: string): string {
  const colour = offset <= 0 ? typeOf(-offset, FILLED_TYPES, FILLED_HUES) : typeOf(offset - 1, EMPTY_TYPES, EMPTY_HUES);
  return forSpin(colour, spin);
}

/** The `#rrggbb` colour of an orbital by class (HOMO, LUMO, other filled, other empty), paler for spin-down. */
export function classColour(offset: number, spin: string): string {
  return forSpin(offset === 0 ? HOMO_CLASS : offset === 1 ? LUMO_CLASS : offset < 0 ? OTHER_FILLED_CLASS : OTHER_EMPTY_CLASS, spin);
}

/** The `#rrggbb` colour of an orbital by type or by class. */
export function roleColour(colouring: RoleColouring, offset: number, spin: string): string {
  return colouring === "class" ? classColour(offset, spin) : typeColour(offset, spin);
}

/** The name of an orbital's class: HOMO, LUMO, other filled or other empty. */
export function className(offset: number): string {
  return offset === 0 ? "HOMO" : offset === 1 ? "LUMO" : offset < 0 ? "other filled" : "other empty";
}
