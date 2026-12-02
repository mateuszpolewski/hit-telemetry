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
 * At most `max` indexes from 0..length-1 at a fixed step, always ending on the last index. The final
 * regular index gives way to the last one when they would sit closer than half a step.
 */
export function spreadIndexes(length: number, max: number): number[] {
  if (length <= max) {
    return Array.from({ length }, (_, i) => i);
  }
  const last = length - 1;
  const step = Math.ceil(last / (max - 1));
  const indexes: number[] = [];
  for (let i = 0; i < last; i += step) {
    indexes.push(i);
  }
  if (indexes.length > 1 && last - indexes.at(-1)! < step / 2) {
    indexes.pop();
  }
  indexes.push(last);
  return indexes;
}
