import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { SessionDetail, sessionUrl, SetDetail, setUrl } from './session.models';

export interface SessionChanges {
  /** New notes, or undefined when unchanged. */
  notes?: string;
  /** New TUT per set id, only for sets that changed. */
  tutBySetId: ReadonlyMap<string, number | null>;
}

@Injectable({ providedIn: 'root' })
export class SessionsApi {
  private readonly http = inject(HttpClient);

  /** Sends only what changed: one PATCH for the notes, one per edited set. */
  async save(sessionId: string, changes: SessionChanges): Promise<void> {
    const requests: Promise<SessionDetail | SetDetail>[] = [];
    if (changes.notes !== undefined) {
      requests.push(firstValueFrom(this.http.patch<SessionDetail>(sessionUrl(sessionId), { notes: changes.notes })));
    }
    for (const [setId, tutSeconds] of changes.tutBySetId) {
      requests.push(firstValueFrom(this.http.patch<SetDetail>(setUrl(setId), { tutSeconds })));
    }
    await Promise.all(requests);
  }
}
