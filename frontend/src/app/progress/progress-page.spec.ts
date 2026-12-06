import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { provideRouter } from '@angular/router';
import { ExcludeRangeDialog } from './exclude-range-dialog';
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

  afterEach(() => http.verify());

  async function respond(url: string, body: object): Promise<void> {
    TestBed.tick();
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

  it('reports a failed load with the problem detail', async () => {
    TestBed.tick();
    http
      .expectOne(EXERCISES_URL)
      .flush({ title: 'Internal Server Error', detail: 'Database unavailable' }, { status: 500, statusText: '' });
    await fixture.whenStable();

    expect(element.querySelector('[role=alert]')?.textContent).toContain('Database unavailable');
  });
});
