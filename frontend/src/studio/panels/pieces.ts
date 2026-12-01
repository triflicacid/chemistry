/**
 * Finds where one molecule's text begins in the whole's text, where molecules are separated by dots.
 *
 * @param earlier the text of each preceding molecule, which says how many identical pieces to skip
 * @returns the start offset, or null if the whole does not hold it or `own` is null
 */
export function startOf(whole: string, own: string | null, earlier: readonly (string | null)[]): number | null {
  if (own === null) {
    return null;
  }

  let skip = earlier.filter((text) => text === own).length;
  let at = 0;
  for (const piece of whole.split(".")) {
    if (piece === own) {
      if (skip === 0) {
        return at;
      }
      skip--;
    }
    at += piece.length + 1;
  }
  return null;
}
