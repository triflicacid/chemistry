import {diverging, symmetricLimit} from "../../render/scale";
import type {ChargesResult} from "../session/messages";

/** Partial charges drawn as colours. */
export interface ChargeScale {
  /** Colour by atom identifier, for atoms that have a charge. */
  colours: Map<string, string>;
  /** Charge by atom identifier, in elementary charges. */
  charges: Map<string, number>;
  /** The charge, in elementary charges, at which the colour is strongest. */
  limit: number;
}

/** Colours atoms by partial charge on a scale centred on zero; null if there are no charges. */
export function chargeScale(result: ChargesResult | null): ChargeScale | null {
  if (!result || result.status !== "complete" || result.charges.length === 0) {
    return null;
  }

  const limit = symmetricLimit(result.charges.map(({ charge }) => charge));
  return {
    colours: new Map(result.charges.map(({ id, charge }) => [id, diverging(charge, limit)])),
    charges: new Map(result.charges.map(({ id, charge }) => [id, charge])),
    limit,
  };
}
