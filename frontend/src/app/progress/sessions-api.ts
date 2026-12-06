import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import {
  exercisePerformedUrl,
  PerformedRangeResult,
  performedUrl,
  SessionDetail,
  sessionUrl,
  SetDetail,
  setUrl,
} from './session.models';

export interface SessionChanges {
  /** New notes, or undefined when unchanged. */
  notes?: string;
  /** New TUT per set id, only for sets that changed. */
  tutBySetId: ReadonlyMap<string, number | null>;
  /** New performed flag per set id, only for sets that changed. */
  performedBySetId: ReadonlyMap<string, boolean>;
}

@Injectable({ providedIn: 'root' })
export class SessionsApi {
  private readonly http = inject(HttpClient);

  /** Sends only what changed: one PATCH for the notes, one per edited TUT and one PUT per changed flag. */
  async save(sessionId: string, changes: SessionChanges): Promise<void> {
    const requests: Promise<SessionDetail | SetDetail>[] = [];
    if (changes.notes !== undefined) {
      requests.push(firstValueFrom(this.http.patch<SessionDetail>(sessionUrl(sessionId), { notes: changes.notes })));
    }
    for (const [setId, tutSeconds] of changes.tutBySetId) {
      requests.push(firstValueFrom(this.http.patch<SetDetail>(setUrl(setId), { tutSeconds })));
    }
    for (const [setId, performed] of changes.performedBySetId) {
      requests.push(firstValueFrom(this.http.put<SetDetail>(performedUrl(setId), { performed })));
    }
    await Promise.all(requests);
  }

  /** Marks every set of one exercise in sessions dated `from`..`to` (inclusive, YYYY-MM-DD). */
  setPerformedInRange(
    exerciseId: string,
    range: { from: string; to: string; performed: boolean },
  ): Promise<PerformedRangeResult> {
    return firstValueFrom(this.http.put<PerformedRangeResult>(exercisePerformedUrl(exerciseId), range));
  }
}
