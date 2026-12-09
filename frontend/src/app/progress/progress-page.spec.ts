import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { provideRouter } from '@angular/router';
import { COPY_DISMISSALS_URL, COPY_SUGGESTIONS_URL, CopySuggestion, DismissedRun } from './copy-suggestions';
import { ExcludeRangeDialog } from './exclude-range-dialog';
import { daysAgo } from '../shared/days-ago';
import { ProgressPage } from './progress-page';
import { EXERCISES_URL, ExerciseProgression, ExerciseSummary, progressionUrl } from './progression.models';

const chestPress: ExerciseSummary = {
  id: 'chest',
  name: 'Chest Press',
  sessionCount: 4,
  firstSessionDate: '2026-03-03',
  lastSessionDate: '2026-03-24',
  latestE1rmKg: 96,
  bestE1rmKg: 99,
  trend: { status: 'PLATEAU', sessionsSinceRecord: 3, lastRecordDate: '2026-03-03' },
};

const legPress: ExerciseSummary = {
  ...chestPress,
  id: 'leg',
  name: 'Leg Press',
  latestE1rmKg: 180,
  trend: { status: 'PROGRESSING', sessionsSinceRecord: 0, lastRecordDate: '2026-03-24' },
};

function progression(summary: ExerciseSummary): ExerciseProgression {
  return {
    id: summary.id,
    name: summary.name,
    bestE1rmKg: 99,
    trend: summary.trend,
    sessions: [
      { sessionId: 's1', date: '2026-03-03', weightKg: 80, reps: 7, tutSeconds: 80, e1rmKg: 98.67, personalRecord: false, performed: true },
      { sessionId: 's2', date: '2026-03-10', weightKg: 82.5, reps: 6, tutSeconds: null, e1rmKg: 99, personalRecord: true, performed: true },
      { sessionId: 's3', date: '2026-03-17', weightKg: 80, reps: 6, tutSeconds: 74, e1rmKg: 96, personalRecord: false, performed: true },
    ],
  };
}

describe('ProgressPage', () => {
  let fixture: ComponentFixture<ProgressPage>;
  let http: HttpTestingController;
  let element: HTMLElement;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [ProgressPage],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(ProgressPage);
    element = fixture.nativeElement as HTMLElement;
  });

  afterEach(() => {
    suggestions = [];
    dismissedRuns = [];
    http.verify();
  });

  /** What pending copy-paste suggestion requests are answered with. */
  let suggestions: CopySuggestion[] = [];
  /** What pending confirmed-run requests are answered with. */
  let dismissedRuns: DismissedRun[] = [];

  /** Answers the background copy-paste requests: suggestions and runs confirmed as real. */
  function flushCopyRequests(): void {
    http.match(COPY_SUGGESTIONS_URL).forEach((request) => request.flush(suggestions));
    http
      .match((request) => request.method === 'GET' && request.url === COPY_DISMISSALS_URL)
      .forEach((request) => request.flush(dismissedRuns));
  }

  async function respond(url: string, body: object): Promise<void> {
    TestBed.tick();
    flushCopyRequests();
    http.expectOne(url).flush(body);
    // Not whenStable(): the next request (the selected exercise) may already be pending.
    await Promise.resolve();
    TestBed.tick();
  }

  it('invites an import when there is no data', async () => {
    await respond(EXERCISES_URL, []);

    expect(element.textContent).toContain('No training data yet');
    expect(element.querySelector('a[href="/imports"]')).not.toBeNull();
  });

  it('opens the most recently trained exercise and flags its plateau', async () => {
    await respond(EXERCISES_URL, [chestPress, legPress]);
    await respond(progressionUrl('chest'), progression(chestPress));

    expect(element.querySelector('h1')?.textContent).toContain('Chest Press');
    expect(element.querySelector('[role=status]')?.textContent).toContain('No new e1RM record in 3 sessions');
    expect(element.querySelector('[aria-current=page]')?.textContent).toContain('Chest Press');
    expect(element.querySelectorAll('app-trend-chart')).toHaveLength(3);
  });

  it('tells how long ago each exercise was last trained', async () => {
    await respond(EXERCISES_URL, [chestPress, legPress]);
    await respond(progressionUrl('chest'), progression(chestPress));

    const labels = [...element.querySelectorAll('.exercise-list .last-trained')].map((label) =>
      label.textContent!.trim(),
    );
    expect(labels).toEqual([0, 1].map(() => daysAgo('2026-03-24', new Date(), 'en-US', 'narrow')));
    const sessionsNote = element.querySelectorAll('.stat-note')[2].textContent!.replace(/\s+/g, ' ');
    expect(sessionsNote).toContain(`Last on Mar 17, 2026 · ${daysAgo('2026-03-17', new Date(), 'en-US')}`);
  });

  it('shows the exercise named in the route', async () => {
    fixture.componentRef.setInput('exerciseId', 'leg');
    await respond(EXERCISES_URL, [chestPress, legPress]);
    await respond(progressionUrl('leg'), progression(legPress));

    expect(element.querySelector('h1')?.textContent).toContain('Leg Press');
    expect(element.querySelector('[role=status]')).toBeNull();
  });

  it('lists dropped exercises separately and explains why they are not rated', async () => {
    const legCurl: ExerciseSummary = {
      ...chestPress,
      id: 'curl',
      name: 'Leg Curl',
      trend: { status: 'INACTIVE', sessionsSinceRecord: 3, lastRecordDate: '2026-03-03' },
    };
    fixture.componentRef.setInput('exerciseId', 'curl');
    await respond(EXERCISES_URL, [legPress, legCurl]);
    await respond(progressionUrl('curl'), progression(legCurl));

    const groups = [...element.querySelectorAll('.exercise-list ul')].map((list) =>
      [...list.querySelectorAll('.exercise-name')].map((name) => name.textContent?.trim()),
    );
    expect(groups).toEqual([['Leg Press'], ['Leg Curl']]);
    expect(element.querySelectorAll('.list-heading')[1]?.textContent).toContain('Not trained recently');
    expect(element.querySelector('[role=status]')?.textContent).toContain('Not trained since Mar 17, 2026');
    expect(element.textContent).not.toContain('No new e1RM record');
  });

  it('summarises records and change since the first session', async () => {
    await respond(EXERCISES_URL, [chestPress]);
    await respond(progressionUrl('chest'), progression(chestPress));

    const stats = element.querySelector('.stats')!.textContent!;
    expect(stats).toContain('1 personal record');
    expect(stats).toContain('▼ -2.7 kg since Mar 3');
    expect(stats).toContain('Last on Mar 17, 2026');
  });

  it('offers every value as a table', async () => {
    await respond(EXERCISES_URL, [chestPress]);
    await respond(progressionUrl('chest'), progression(chestPress));

    (element.querySelector('.table-toggle button') as HTMLButtonElement).click();
    await fixture.whenStable();

    const rows = element.querySelectorAll('#session-table tbody tr');
    expect(rows).toHaveLength(3);
    expect(rows[1].textContent).toContain('Personal record');
    expect(rows[1].textContent).toContain('—');
  });

  it('leaves sessions not performed out of the stats but keeps them reachable in the table', async () => {
    const withSkipped = progression(chestPress);
    withSkipped.sessions.push({
      sessionId: 's4',
      date: '2026-03-24',
      weightKg: 80,
      reps: 6,
      tutSeconds: null,
      e1rmKg: null,
      personalRecord: false,
      performed: false,
    });
    await respond(EXERCISES_URL, [chestPress]);
    await respond(progressionUrl('chest'), withSkipped);

    const sessionsTile = [...element.querySelectorAll('.stat')].find((stat) =>
      stat.querySelector('dt')?.textContent?.includes('Sessions'),
    )!;
    expect(sessionsTile.querySelector('.stat-value')?.textContent?.trim()).toBe('3');
    expect(sessionsTile.textContent).toContain('Last on Mar 17, 2026');

    (element.querySelector('.table-toggle button') as HTMLButtonElement).click();
    await fixture.whenStable();
    const rows = element.querySelectorAll('#session-table tbody tr');
    expect(rows).toHaveLength(4);
    expect(rows[3].textContent).toContain('Not performed');
  });

  it('opens the range dialog for the shown exercise and reloads after it is applied', async () => {
    HTMLDialogElement.prototype.showModal ??= function (this: HTMLDialogElement) {
      this.setAttribute('open', '');
    };
    await respond(EXERCISES_URL, [chestPress]);
    await respond(progressionUrl('chest'), progression(chestPress));

    (element.querySelector('.exclude-button') as HTMLButtonElement).click();
    await fixture.whenStable();
    const dialog = fixture.debugElement.query(By.directive(ExcludeRangeDialog));
    expect(dialog.nativeElement.querySelector('dialog').open).toBe(true);
    expect(dialog.nativeElement.textContent).toContain('Chest Press');

    (dialog.componentInstance as ExcludeRangeDialog).applied.emit({
      mode: 'exclude',
      result: { updatedSets: 6, updatedSessions: 3 },
    });
    await respond(EXERCISES_URL, [chestPress]);
    http.expectOne(progressionUrl('chest')).flush(progression(chestPress));
    await fixture.whenStable();

    expect(element.querySelector('.range-message')?.textContent).toContain('Excluded 3 sessions.');
  });

  const copied: CopySuggestion = {
    exerciseId: 'chest',
    exerciseName: 'Chest Press',
    originalDate: '2026-03-03',
    from: '2026-03-10',
    to: '2026-03-17',
    sessionCount: 2,
    sets: [
      { weightKg: 80, reps: 7 },
      { weightKg: 40, reps: 3 },
    ],
  };
  const confirmed: DismissedRun = {
    exerciseId: 'chest',
    exerciseName: 'Chest Press',
    originalDate: '2026-03-03',
    to: '2026-03-17',
  };

  async function showWithSuggestions(runs: CopySuggestion[]): Promise<void> {
    suggestions = runs;
    await respond(EXERCISES_URL, [chestPress, legPress]);
    await respond(progressionUrl('chest'), progression(chestPress));
  }

  it('flags suspected copy-paste runs in the list and on the exercise', async () => {
    await showWithSuggestions([copied]);

    const items = element.querySelectorAll('.exercise-list li');
    expect(items[0].querySelector('app-copy-marker')?.getAttribute('title')).toBe('2 sessions look copy-pasted');
    expect(items[1].querySelector('app-copy-marker')).toBeNull();
    const notice = element.querySelector('app-copy-suggestion-notice')!;
    expect(notice.textContent).toMatch(/2 sessions from Mar 10, 2026 to\s+Mar 17, 2026 repeat the Mar 3, 2026/);
    expect(notice.textContent).toContain('80 kg × 7 + 40 kg × 3');
  });

  it('opens the exclude dialog prefilled with a suggested run', async () => {
    HTMLDialogElement.prototype.showModal ??= function (this: HTMLDialogElement) {
      this.setAttribute('open', '');
    };
    await showWithSuggestions([copied]);

    element.querySelector<HTMLButtonElement>('app-copy-suggestion-notice button.primary')!.click();
    await fixture.whenStable();

    const dates = [...element.querySelectorAll<HTMLInputElement>('app-exclude-range-dialog input[type=date]')];
    expect(dates.map((input) => input.value)).toEqual(['2026-03-10', '2026-03-17']);
  });

  it('remembers a run confirmed as real and stops suggesting it', async () => {
    await showWithSuggestions([copied]);

    const dismiss = [...element.querySelectorAll<HTMLButtonElement>('app-copy-suggestion-notice button')].find(
      (button) => button.textContent!.includes('They were real'),
    )!;
    dismiss.click();
    await fixture.whenStable();

    const request = http.expectOne({ method: 'POST', url: COPY_DISMISSALS_URL });
    expect(request.request.body).toEqual({ exerciseId: 'chest', originalDate: '2026-03-03', to: '2026-03-17' });
    request.flush(null, { status: 204, statusText: 'No Content' });
    suggestions = [];
    dismissedRuns = [confirmed];
    await vi.waitFor(() => {
      TestBed.tick();
      flushCopyRequests();
      expect(element.querySelector('app-confirmed-run-note')).not.toBeNull();
    });
    await fixture.whenStable();

    expect(element.querySelector('app-copy-suggestion-notice')).toBeNull();
    expect(element.querySelector('app-copy-marker')).toBeNull();
    expect(element.querySelector('app-confirmed-run-note')!.textContent).toMatch(
      /Sessions repeating the Mar 3, 2026 workout, through\s+Mar 17, 2026, were confirmed as real/,
    );
  });

  it('suggests a confirmed run again when the confirmation is undone', async () => {
    dismissedRuns = [confirmed, { ...confirmed, exerciseId: 'leg', exerciseName: 'Leg Press' }];
    await showWithSuggestions([]);
    const notes = element.querySelectorAll('app-confirmed-run-note');
    expect(notes).toHaveLength(1);

    notes[0].querySelector('button')!.click();
    await fixture.whenStable();

    const request = http.expectOne({ method: 'DELETE', url: `${COPY_DISMISSALS_URL}/chest/2026-03-03` });
    request.flush(null, { status: 204, statusText: 'No Content' });
    suggestions = [copied];
    dismissedRuns = [];
    await vi.waitFor(() => {
      TestBed.tick();
      flushCopyRequests();
      expect(element.querySelector('app-copy-suggestion-notice')).not.toBeNull();
    });

    expect(element.querySelector('app-confirmed-run-note')).toBeNull();
  });

  it('keeps the confirmation and explains when undoing it fails', async () => {
    dismissedRuns = [confirmed];
    await showWithSuggestions([]);

    element.querySelector<HTMLButtonElement>('app-confirmed-run-note button')!.click();
    await fixture.whenStable();
    http
      .expectOne({ method: 'DELETE', url: `${COPY_DISMISSALS_URL}/chest/2026-03-03` })
      .flush({ title: 'Not Found', detail: 'Dismissal chest/2026-03-03 not found' }, { status: 404, statusText: '' });
    await vi.waitFor(() => expect(element.querySelector('.alert')).not.toBeNull());

    expect(element.querySelector('.alert')!.textContent).toContain('Could not save');
    expect(element.querySelector('app-confirmed-run-note')).not.toBeNull();
  });

  it('reports a failed load with the problem detail', async () => {
    TestBed.tick();
    flushCopyRequests();
    http
      .expectOne(EXERCISES_URL)
      .flush({ title: 'Internal Server Error', detail: 'Database unavailable' }, { status: 500, statusText: '' });
    await fixture.whenStable();

    expect(element.querySelector('[role=alert]')?.textContent).toContain('Database unavailable');
  });

  it('says a linked exercise is not in the history instead of offering a retry', async () => {
    fixture.componentRef.setInput('exerciseId', 'gone');
    await respond(EXERCISES_URL, [chestPress, legPress]);
    TestBed.tick();
    http
      .expectOne(progressionUrl('gone'))
      .flush({ title: 'Resource not found', detail: 'Exercise gone not found' }, { status: 404, statusText: '' });
    await fixture.whenStable();

    const alert = element.querySelector('.detail [role=alert]')!;
    expect(alert.textContent).toContain('This exercise is not in your training history.');
    expect(alert.querySelector('a')?.getAttribute('href')).toBe('/progress');
    expect(alert.querySelector('button')).toBeNull();
  });
});
