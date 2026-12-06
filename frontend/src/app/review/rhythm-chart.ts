import { DatePipe } from '@angular/common';
import { Component, computed, inject, input, LOCALE_ID } from '@angular/core';
import { isBreak, restScale, utc, weekColumns, YearAxis } from './rhythm-layout';
import { Rhythm } from './review.models';

const DAY_MS = 86_400_000;

/**
 * Weekly training rhythm on one January – December axis: frequency phases, a column per week and the rest
 * before each workout, with the typical rest of each phase as a dashed line.
 */
@Component({
  selector: 'app-rhythm-chart',
  imports: [DatePipe],
  templateUrl: './rhythm-chart.html',
  styleUrl: './rhythm-chart.scss',
  host: { role: 'region', 'aria-labelledby': 'rhythm-heading' },
})
export class RhythmChart {

  readonly year = input.required<number>();
  readonly rhythm = input.required<Rhythm>();

  private readonly monthFormat = new Intl.DateTimeFormat(inject(LOCALE_ID), {
    month: 'short',
    timeZone: 'UTC',
  });

  private readonly axis = computed(() => new YearAxis(this.year()));
  protected readonly months = computed(() => this.axis().months(this.monthFormat));
  protected readonly strip = computed(() => weekColumns(this.axis(), this.rhythm().weeks));
  protected readonly scale = computed(() => restScale(this.rhythm().rests));

  protected readonly phases = computed(() =>
    this.rhythm().phases.map((p) => ({
      ...p,
      x: this.axis().x(p.from),
      width: Math.max(this.axis().x(utc(p.to) + DAY_MS) - this.axis().x(p.from), 3),
      restY: p.typicalRestDays === null ? null : this.scale().y(p.typicalRestDays),
    })),
  );

  protected readonly rests = computed(() =>
    this.rhythm().rests.map((r) => ({
      ...r,
      x: this.axis().x(r.date),
      y: this.scale().y(r.days),
      isBreak: isBreak(r),
    })),
  );

  protected readonly restSummary = computed(
    () =>
      'Rest between workouts. ' +
      this.rhythm()
        .phases.map(
          (p) => `${p.perWeek} per week: typical rest ${p.typicalRestDays ?? 'unknown'} days`,
        )
        .join('; '),
  );
}
