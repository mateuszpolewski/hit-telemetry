export interface SetDetail {
  id: string;
  exerciseId: string;
  exerciseName: string;
  weightKg: number;
  reps: number;
  tutSeconds: number | null;
  e1rmKg: number | null;
  reachedFailure: boolean;
  setOrder: number;
  notes: string | null;
  /** False when the set was logged (e.g. copied forward) but not actually done. */
  performed: boolean;
}

export interface SessionDetail {
  id: string;
  date: string;
  notes: string | null;
  sets: SetDetail[];
}

/** Result of marking one exercise's sets performed or not across a date range. */
export interface PerformedRangeResult {
  updatedSets: number;
  updatedSessions: number;
}

/** Mirrors the backend limits in SessionMessages. */
export const MAX_NOTES_LENGTH = 2000;
export const MAX_TUT_SECONDS = 3600;

export function sessionUrl(sessionId: string): string {
  return `/api/sessions/${encodeURIComponent(sessionId)}`;
}

export function setUrl(setId: string): string {
  return `/api/sets/${encodeURIComponent(setId)}`;
}

export function performedUrl(setId: string): string {
  return `${setUrl(setId)}/performed`;
}

export function exercisePerformedUrl(exerciseId: string): string {
  return `/api/exercises/${encodeURIComponent(exerciseId)}/performed`;
}
