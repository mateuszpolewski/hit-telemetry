/** Minimal scale helpers for the hand-rolled SVG charts. */

/** Round tick values covering [min, max] with roughly `count` intervals (1, 2, 2.5 or 5 × 10^n steps). */
export function niceTicks(min: number, max: number, count = 4): number[] {
  if (!Number.isFinite(min) || !Number.isFinite(max)) {
    return [];
  }
  if (min === max) {
    const pad = Math.abs(min) * 0.1 || 1;
    min -= pad;
    max += pad;
  }
  const rawStep = (max - min) / count;
  const magnitude = 10 ** Math.floor(Math.log10(rawStep));
  const step = [1, 2, 2.5, 5, 10].map((f) => f * magnitude).find((s) => s >= rawStep) ?? 10 * magnitude;
  const start = Math.floor(min / step) * step;
  const end = Math.ceil(max / step) * step;
  const ticks: number[] = [];
  for (let value = start; value <= end + step / 2; value += step) {
    ticks.push(Number(value.toFixed(10)));
  }
  return ticks;
}

/** Maps a domain onto a pixel range linearly; a zero-width domain maps to the range midpoint. */
export function linearScale(domain: [number, number], range: [number, number]): (value: number) => number {
  const [d0, d1] = domain;
  const [r0, r1] = range;
  if (d0 === d1) {
    return () => (r0 + r1) / 2;
  }
  return (value) => r0 + ((value - d0) / (d1 - d0)) * (r1 - r0);
}

/** Splits a series at missing values so a line never bridges a gap. */
export function segments<T>(items: T[], present: (item: T) => boolean): T[][] {
  const result: T[][] = [];
  let current: T[] = [];
  for (const item of items) {
    if (present(item)) {
      current.push(item);
    } else if (current.length > 0) {
      result.push(current);
      current = [];
    }
  }
  if (current.length > 0) {
    result.push(current);
  }
  return result;
}

/**
 * Indexes of points to label on a time axis: left to right, each at least `minGap` pixels from the previous
 * one and with a different label, always ending on the last point. Spacing by position rather than by index
 * keeps labels apart when sessions are unevenly spread in time.
 */
export function axisLabelIndexes(xs: number[], labels: string[], minGap: number): number[] {
  const fits = (from: number, to: number) => xs[to] - xs[from] >= minGap && labels[to] !== labels[from];
  const indexes: number[] = [];
  const last = xs.length - 1;
  for (let i = 0; i < last; i++) {
    if (indexes.length === 0 || fits(indexes.at(-1)!, i)) {
      indexes.push(i);
    }
  }
  while (indexes.length > 0 && !fits(indexes.at(-1)!, last)) {
    indexes.pop();
  }
  if (last >= 0) {
    indexes.push(last);
  }
  return indexes;
}
