export type TrendStatus = 'INSUFFICIENT_DATA' | 'PROGRESSING' | 'PLATEAU' | 'INACTIVE';

export interface Trend {
  status: TrendStatus;
  sessionsSinceRecord: number | null;
  lastRecordDate: string | null;
}

export interface ExerciseSummary {
  id: string;
  name: string;
  sessionCount: number;
  firstSessionDate: string;
  lastSessionDate: string;
  latestE1rmKg: number | null;
  bestE1rmKg: number | null;
  trend: Trend;
}

export interface SessionPoint {
  sessionId: string;
  date: string;
  weightKg: number;
  reps: number;
  tutSeconds: number | null;
  /** Null when the session was logged but not performed. */
  e1rmKg: number | null;
  personalRecord: boolean;
  /** False when the athlete marked the exercise's sets in this session as not actually done. */
  performed: boolean;
}

export interface ExerciseProgression {
  id: string;
  name: string;
  bestE1rmKg: number | null;
  trend: Trend;
  sessions: SessionPoint[];
}

export const EXERCISES_URL = '/api/exercises';

export function progressionUrl(exerciseId: string): string {
  return `${EXERCISES_URL}/${encodeURIComponent(exerciseId)}/progression`;
}
