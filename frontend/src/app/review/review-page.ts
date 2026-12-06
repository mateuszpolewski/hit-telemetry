import { DatePipe, DecimalPipe, PercentPipe } from '@angular/common';
import { HttpClient, httpResource } from '@angular/common/http';
import { Component, computed, effect, inject, input, linkedSignal, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { errorMessage, isMissing } from '../shared/problem-detail';
import { RhythmChart } from './rhythm-chart';
import { recordRate } from './rhythm-layout';
import { YEAR_REVIEWS_URL, YearReview, yearReviewUrl } from './review.models';

@Component({
  selector: 'app-review-page',
  imports: [DatePipe, DecimalPipe, PercentPipe, RhythmChart, RouterLink],
  templateUrl: './review-page.html',
  styleUrl: './review-page.scss',
})
export class ReviewPage {
  /** Route parameter; without it the most recent year with workouts is shown. */
  readonly year = input<string>();

  protected readonly years = httpResource<number[]>(() => YEAR_REVIEWS_URL);

  /** Year tabs oldest to newest, so time reads left to right. */
  protected readonly chronologicalYears = computed(() =>
    this.years.hasValue() ? [...this.years.value()].sort((a, b) => a - b) : [],
  );

  protected readonly selectedYear = computed(() => {
    const fromRoute = Number(this.year());
    if (Number.isInteger(fromRoute) && fromRoute > 0) {
      return fromRoute;
    }
    return this.chronologicalYears().at(-1);
  });

  /** False for a year typed or linked in that has no workouts; it is then not "yours". */
  protected readonly trainedInSelectedYear = computed(() => {
    const year = this.selectedYear();
    return year !== undefined && this.chronologicalYears().includes(year);
  });

  private readonly http = inject(HttpClient);

  /**
   * Reviews already loaded, by year. Once the first year is on screen the others are fetched in the
   * background, so switching years renders at once instead of in the middle of the transition.
   */
  private readonly loaded = signal<ReadonlyMap<number, YearReview>>(new Map());

  protected readonly review = httpResource<YearReview>(() => {
    const year = this.selectedYear();
    return year && !this.loaded().has(year) ? yearReviewUrl(year) : undefined;
  });

  /** Keeps the previous year on screen (dimmed) while the next one loads. */
  protected readonly shown = linkedSignal<YearReview | undefined, YearReview | undefined>({
    source: () => {
      const year = this.selectedYear();
      return (
        (year && this.loaded().get(year)) ||
        (this.review.hasValue() ? this.review.value() : undefined)
      );
    },
    computation: (next, previous) => next ?? previous?.value,
  });

  protected readonly view = computed(() => {
    const review = this.shown();
    if (!review) {
      return undefined;
    }
    const phases = review.rhythm.phases.map((p) => ({ ...p, rate: recordRate(p) }));
    const topRate = Math.max(0.01, ...phases.map((p) => p.rate));
    const topGain = Math.max(0.01, ...review.gains.map((g) => g.bestE1rmKg - g.firstE1rmKg));
    return {
      review,
      phases: phases.map((p) => ({ ...p, rateBar: (p.rate / topRate) * 100 })),
      current: phases.at(-1),
      earlier: phases.length > 1 ? phases.at(-2) : undefined,
      // Ranked by kilograms gained, so the bar shows kilograms; the percentage is printed beside it.
      gains: review.gains.map((g) => {
        const change = g.bestE1rmKg - g.firstE1rmKg;
        return { ...g, change, relative: change / g.firstE1rmKg, bar: (change / topGain) * 100 };
      }),
      workoutChange:
        review.previousYearWorkouts === null ? null : review.workouts - review.previousYearWorkouts,
      tutMinutes: review.tutSeconds === null ? null : Math.round(review.tutSeconds / 60),
    };
  });

  constructor() {
    let prefetched = false;
    effect(() => {
      if (!this.review.hasValue()) {
        return;
      }
      const current = this.review.value();
      this.remember(current);
      if (prefetched) {
        return;
      }
      prefetched = true;
      // A year that fails here simply loads, with its error handling, when it is opened.
      for (const year of this.chronologicalYears().filter((y) => y !== current.year)) {
        this.http.get<YearReview>(yearReviewUrl(year)).subscribe({
          next: (review) => this.remember(review),
          error: () => undefined,
        });
      }
    });
  }

  private remember(review: YearReview): void {
    this.loaded.update((loaded) => new Map(loaded).set(review.year, review));
  }

  protected readonly isMissing = isMissing;

  protected describe(error: unknown): string {
    return errorMessage(error);
  }
}
