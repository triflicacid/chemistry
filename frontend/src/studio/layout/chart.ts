/** Evenly spaced ticks at 1, 2 or 5 times a power of ten, covering the range and possibly starting below or ending above it. */
export function niceTicks(low: number, high: number, count: number): number[] {
  if (!Number.isFinite(low) || !Number.isFinite(high) || count < 1) {
    return [];
  }
  if (high <= low) {
    return [low];
  }

  const rough = (high - low) / count;
  const power = Math.pow(10, Math.floor(Math.log10(rough)));
  const share = rough / power;
  // smallest round step at least the rough one, with slack for logarithm error
  const step = (share <= 1.0001 ? 1 : share <= 2.0001 ? 2 : share <= 5.0001 ? 5 : 10) * power;

  const ticks: number[] = [];
  const first = Math.floor(low / step) * step;
  for (let i = 0; ; i++) {
    // rounded from a whole number of steps so no tick carries accumulated error
    const tick = Number((first + i * step).toPrecision(12));
    ticks.push(tick);
    if (tick >= high - step * 1e-9) {
      break;
    }
  }
  return ticks;
}

/** The index of the point nearest `x` (xs increasing), or -1 if there are none. */
export function nearestIndex(xs: readonly number[], x: number): number {
  let best = -1;
  let gap = Infinity;
  xs.forEach((each, i) => {
    if (Math.abs(each - x) < gap) {
      best = i;
      gap = Math.abs(each - x);
    }
  });
  return best;
}

/** How far each point is from the last, which shows how fast a series settles; the last itself is omitted. */
export function apart(points: readonly { x: number; y: number }[]): { x: number; y: number }[] {
  const settled = points.at(-1)?.y;
  return settled === undefined ? [] : points.slice(0, -1).map(({ x, y }) => ({ x, y: Math.abs(y - settled) }));
}
