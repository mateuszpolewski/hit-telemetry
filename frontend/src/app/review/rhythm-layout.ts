import { BREAK_DAYS, Phase, Rest, Week } from './review.models';

const DAY_MS = 86_400_000;
const STRIP_HEIGHT = 34;
const BLOCK_GAP = 2;
const MONTHS = Array.from({ length: 12 }, (_, i) => i);

/** Milliseconds since the epoch of a calendar date (YYYY-MM-DD), read as UTC so no time zone shifts it. */
export function utc(date: string): number {
  return Date.parse(`${date}T00:00:00Z`);
}

/** Positions on a January 1 – December 31 axis, as percentages of its width. */
export class YearAxis {
  private readonly start: number;
  private readonly span: number;

  constructor(readonly year: number) {
    this.start = Date.UTC(year, 0, 1);
    this.span = Date.UTC(year + 1, 0, 1) - this.start;
  }

  x(date: string | number): number {
    const t = typeof date === 'number' ? date : utc(date);
    return Math.min(100, Math.max(0, ((t - this.start) / this.span) * 100));
  }

  /** Width of a run of whole days starting at {@code date}, clipped to the year. */
  width(date: string, days: number): number {
    const t = utc(date);
    return this.x(t + days * DAY_MS) - this.x(t);
  }

  months(format: Intl.DateTimeFormat): { label: string; x: number }[] {
    return MONTHS.map((m) => ({
      label: format.format(Date.UTC(this.year, m, 1)),
      x: this.x(Date.UTC(this.year, m, 1)),
    }));
  }
}

export interface WeekColumn {
  x: number;
  width: number;
  off: boolean;
  /** Bottom-up blocks, records first. */
  blocks: { record: boolean }[];
  label: string;
}

export function weekColumns(
  axis: YearAxis,
  weeks: Week[],
): { columns: WeekColumn[]; blockHeight: number } {
  const most = Math.max(2, ...weeks.map((w) => w.workouts));
  return {
    blockHeight: (STRIP_HEIGHT - (most - 1) * BLOCK_GAP) / most,
    columns: weeks.map((w) => {
      const start = Math.max(utc(w.start), Date.UTC(axis.year, 0, 1));
      return {
        x: axis.x(start),
        width: axis.x(utc(w.start) + 7 * DAY_MS) - axis.x(start),
        off: w.workouts === 0,
        blocks: Array.from({ length: w.workouts }, (_, i) => ({ record: i < w.recordWorkouts })),
        label: w.start,
      };
    }),
  };
}

export interface RestScale {
  max: number;
  ticks: number[];
  y(days: number): number;
}

/** Whole weeks from 0 to at least three; a long break is clipped at four weeks so it does not flatten the rest. */
export function restScale(rests: Rest[]): RestScale {
  const longest = Math.max(0, ...rests.map((r) => r.days));
  const max = longest > 21 ? 28 : 21;
  return {
    max,
    ticks: Array.from({ length: max / 7 + 1 }, (_, i) => i * 7),
    y: (days) => (1 - Math.min(days, max) / max) * 100,
  };
}

export function isBreak(rest: Rest): boolean {
  return rest.days >= BREAK_DAYS;
}

/** Share of the phase's workouts that set at least one personal record. */
export function recordRate(phase: Phase): number {
  return phase.workouts ? phase.recordWorkouts / phase.workouts : 0;
}
