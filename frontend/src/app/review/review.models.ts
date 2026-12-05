export interface Week {
  /** Monday of the week (YYYY-MM-DD); the first week may start in the previous year. */
  start: string;
  workouts: number;
  recordWorkouts: number;
}

export interface Rest {
  date: string;
  /** Days since the previous workout, which may fall in the previous year. */
  days: number;
}

export interface Phase {
  from: string;
  to: string;
  perWeek: number;
  workouts: number;
  recordWorkouts: number;
  /** Median rest between workouts in the phase, breaks excluded; null with a single workout. */
  typicalRestDays: number | null;
}

export interface Rhythm {
  weeksTrained: number;
  weeksTracked: number;
  longestStreakWeeks: number;
  weeks: Week[];
  rests: Rest[];
  phases: Phase[];
}

export interface Gain {
  exerciseId: string;
  name: string;
  firstE1rmKg: number;
  bestE1rmKg: number;
}

export interface Stalled {
  exerciseId: string;
  name: string;
  sessionsSinceRecord: number;
  lastRecordDate: string;
}

export interface YearReview {
  year: number;
  firstWorkout: string;
  lastWorkout: string;
  /** The athlete's history begins in this year, so it covers only part of it. */
  startsAtFirstWorkout: boolean;
  workouts: number;
  previousYearWorkouts: number | null;
  records: number;
  workoutsWithRecord: number;
  rhythm: Rhythm;
  gains: Gain[];
  plateaus: { broken: number; open: Stalled[] };
  tutSeconds: number | null;
}

export const YEAR_REVIEWS_URL = '/api/year-reviews';

/** A rest at least this long is drawn as a break (matches the API's rule). */
export const BREAK_DAYS = 14;

export function yearReviewUrl(year: number): string {
  return `${YEAR_REVIEWS_URL}/${year}`;
}
