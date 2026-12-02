import {Color} from "three";

/** The colour of the most negative value, where electrons are plentiful. */
export const NEGATIVE_COLOUR = "#d7301f";

/** The colour of zero on a diverging scale. */
export const NEUTRAL_COLOUR = "#f4f4f4";

/** The colour of the most positive value, where electrons are scarce. */
export const POSITIVE_COLOUR = "#2166d3";

/** The smallest range a scale covers, so near-zero values do not look like real charges. */
export const MIN_LIMIT = 0.05;

const NEGATIVE = new Color(NEGATIVE_COLOUR);
const NEUTRAL = new Color(NEUTRAL_COLOUR);
const POSITIVE = new Color(POSITIVE_COLOUR);

/** The scale limit for these values: their largest magnitude, at least {@link MIN_LIMIT}. */
export function symmetricLimit(values: Iterable<number>): number {
  let limit = MIN_LIMIT;
  for (const value of values) {
    if (Number.isFinite(value)) {
      limit = Math.max(limit, Math.abs(value));
    }
  }
  return limit;
}

/** Colours a value from red (negative) to blue (positive) as a CSS hex string; beyond `limit` it stops getting stronger. */
export function diverging(value: number, limit: number): string {
  const amount = limit > 0 && Number.isFinite(value) ? Math.max(-1, Math.min(1, value / limit)) : 0;
  const colour = NEUTRAL.clone().lerp(amount < 0 ? NEGATIVE : POSITIVE, Math.abs(amount));
  return `#${colour.getHexString()}`;
}

/** A CSS gradient from the negative to the positive colour, for a legend. */
export function divergingGradient(): string {
  return `linear-gradient(to right, ${NEGATIVE_COLOUR}, ${NEUTRAL_COLOUR}, ${POSITIVE_COLOUR})`;
}
