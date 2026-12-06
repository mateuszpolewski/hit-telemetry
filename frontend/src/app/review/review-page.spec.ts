import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { ReviewPage } from './review-page';
import { YEAR_REVIEWS_URL, YearReview, yearReviewUrl } from './review.models';

const review2026: YearReview = {
  year: 2026,
  firstWorkout: '2026-01-05',
  lastWorkout: '2026-03-23',
  startsAtFirstWorkout: false,
  workouts: 16,
  previousYearWorkouts: 10,
  records: 7,
  workoutsWithRecord: 6,
  rhythm: {
    weeksTrained: 11,
    weeksTracked: 13,
    longestStreakWeeks: 8,
    weeks: [
      { start: '2025-12-29', workouts: 0, recordWorkouts: 0 },
      { start: '2026-01-05', workouts: 2, recordWorkouts: 1 },
    ],
    rests: [
      { date: '2026-01-05', days: 21 },
      { date: '2026-01-08', days: 3 },
    ],
    phases: [
      {
        from: '2026-01-05',
        to: '2026-02-26',
        perWeek: 2,
        workouts: 12,
        recordWorkouts: 3,
        typicalRestDays: 3,
      },
      {
        from: '2026-03-02',
        to: '2026-03-23',
        perWeek: 1,
        workouts: 4,
        recordWorkouts: 3,
        typicalRestDays: 7,
      },
    ],
  },
  gains: [
    { exerciseId: 'leg', name: 'Leg Press', firstE1rmKg: 100, bestE1rmKg: 120 },
    { exerciseId: 'curl', name: 'Curl', firstE1rmKg: 5, bestE1rmKg: 15 },
  ],
  plateaus: {
    broken: 2,
    open: [
      { exerciseId: 'curl', name: 'Curl', sessionsSinceRecord: 4, lastRecordDate: '2026-02-02' },
    ],
  },
  tutSeconds: null,
};

describe('ReviewPage', () => {
  let fixture: ComponentFixture<ReviewPage>;
  let http: HttpTestingController;
  let element: HTMLElement;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [ReviewPage],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(ReviewPage);
    element = fixture.nativeElement as HTMLElement;
  });

  afterEach(() => http.verify());

  async function respond(url: string, body: object): Promise<void> {
    TestBed.tick();
    http.expectOne(url).flush(body);
    await Promise.resolve();
    TestBed.tick();
  }

  function text(selector: string): string {
    return element.querySelector(selector)?.textContent?.replace(/\s+/g, ' ').trim() ?? '';
  }

  it('opens the most recent year and shows its rhythm', async () => {
    await respond(YEAR_REVIEWS_URL, [2026, 2025]);
    await respond(yearReviewUrl(2026), review2026);

    expect(text('h1')).toBe('Your 2026');
    expect([...element.querySelectorAll('.years a')].map((a) => a.textContent)).toEqual(['2025', '2026']);
    expect(element.querySelector('.years [aria-current="page"]')?.textContent).toBe('2026');
    expect(text('.stats')).toContain('+6 vs 2025');
    expect(text('.stats')).toContain('Typical rest now 7 days');
    expect(text('.stats')).toContain('was 3 d until Feb 26');
    expect(element.querySelectorAll('.phase')).toHaveLength(2);
    expect(element.querySelectorAll('.week.off')).toHaveLength(1);
    expect(element.querySelectorAll('.block.record')).toHaveLength(1);
    expect(text('.break-label')).toBe('21 d break');
    const bars = [...element.querySelectorAll<HTMLElement>('.gains .bar span')].map(
      (b) => b.style.width,
    );
    expect(bars).toEqual(['100%', '50%']);
    expect(text('.gains tbody')).toContain('+200%');
    expect(text('.stalled')).toContain('Curl');
    expect(text('.tut')).toContain('No time under tension');
    await respond(yearReviewUrl(2025), { ...review2026, year: 2025, previousYearWorkouts: null });
  });

  it('loads the other years in the background so switching shows them at once', async () => {
    await respond(YEAR_REVIEWS_URL, [2026, 2025]);
    await respond(yearReviewUrl(2026), review2026);
    await respond(yearReviewUrl(2025), { ...review2026, year: 2025, previousYearWorkouts: null });

    fixture.componentRef.setInput('year', '2025');
    TestBed.tick();

    http.expectNone(yearReviewUrl(2025));
    expect(text('h1')).toBe('Your 2025');
    expect(text('.stats')).toContain('first year');
    expect(element.querySelector('.content.stale')).toBeNull();
  });

  it('shows the year from the route', async () => {
    fixture.componentRef.setInput('year', '2025');

    await respond(YEAR_REVIEWS_URL, [2026, 2025]);
    await respond(yearReviewUrl(2025), { ...review2026, year: 2025, previousYearWorkouts: null });

    expect(text('h1')).toBe('Your 2025');
    expect(text('.stats')).toContain('first year');
    expect(element.querySelector('.years [aria-current="page"]')?.textContent).toBe('2025');
    await respond(yearReviewUrl(2026), review2026);
  });

  it('invites an import when there is no training data', async () => {
    await respond(YEAR_REVIEWS_URL, []);

    expect(text('.empty h1')).toBe('No training data yet');
  });

  it('says a year has no workouts instead of offering a retry', async () => {
    fixture.componentRef.setInput('year', '1999');

    await respond(YEAR_REVIEWS_URL, [2026, 2025]);
    TestBed.tick();
    http
      .expectOne(yearReviewUrl(1999))
      .flush(
        { title: 'Resource not found', detail: 'Year review 1999 not found' },
        { status: 404, statusText: '' },
      );
    await fixture.whenStable();

    const alert = element.querySelector('[role=alert]')!;
    expect(element.querySelector('h1')?.textContent?.trim()).toBe('1999');
    expect(alert.textContent).toContain('No workouts logged in 1999.');
    expect(alert.querySelector('a')?.getAttribute('href')).toBe('/review');
    expect(alert.querySelector('button')).toBeNull();
  });
});
