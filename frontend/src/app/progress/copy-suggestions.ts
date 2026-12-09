import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { firstValueFrom } from 'rxjs';

/**
 * A run of sessions that repeat an earlier session's sets exactly, probably copied forward in the
 * tracking app. `from`..`to` covers the copies still counted as performed.
 */
export interface CopySuggestion {
  exerciseId: string;
  exerciseName: string;
  /** The run's first session, taken as the real one. */
  originalDate: string;
  from: string;
  to: string;
  sessionCount: number;
  sets: { weightKg: number; reps: number }[];
}

/** A run the athlete confirmed as real training, so it is no longer suggested unless it grows past `to`. */
export interface DismissedRun {
  exerciseId: string;
  exerciseName: string;
  originalDate: string;
  to: string;
}

export const COPY_SUGGESTIONS_URL = '/api/copy-suggestions';
export const COPY_DISMISSALS_URL = `${COPY_SUGGESTIONS_URL}/dismissals`;

/** "80 kg × 7 + 40 kg × 3" for a working set followed by drop sets. */
export function describeSets(sets: CopySuggestion['sets']): string {
  return sets.map((set) => `${set.weightKg} kg × ${set.reps}`).join(' + ');
}

@Injectable({ providedIn: 'root' })
export class CopySuggestionsApi {
  private readonly http = inject(HttpClient);

  /** Confirms the run as real training so it is not suggested again unless it grows. */
  dismiss(suggestion: CopySuggestion): Promise<void> {
    return firstValueFrom(
      this.http.post<void>(COPY_DISMISSALS_URL, {
        exerciseId: suggestion.exerciseId,
        originalDate: suggestion.originalDate,
        to: suggestion.to,
      }),
    );
  }

  /** Withdraws the confirmation, so the run is suggested again while it still looks copied. */
  undo(run: DismissedRun): Promise<void> {
    const id = `${encodeURIComponent(run.exerciseId)}/${encodeURIComponent(run.originalDate)}`;
    return firstValueFrom(this.http.delete<void>(`${COPY_DISMISSALS_URL}/${id}`));
  }
}
