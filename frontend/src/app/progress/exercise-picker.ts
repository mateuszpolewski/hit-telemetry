import { Component, inject, input } from '@angular/core';
import { Router } from '@angular/router';
import { ExerciseSummary } from './progression.models';
import { TREND_LABELS } from './trend-badge';

export interface ExerciseGroup {
  heading: string;
  exercises: ExerciseSummary[];
}

/**
 * The exercise list squeezed into one native select for narrow screens, where the full list would push
 * the chart of the chosen exercise far below the fold. Status and copy count stay in each option's text.
 */
@Component({
  selector: 'app-exercise-picker',
  template: `
    <label class="label" for="exercise-picker">Exercise</label>
    <select id="exercise-picker" (change)="open($any($event.target).value)">
      @for (group of groups(); track group.heading) {
        <optgroup [label]="group.heading">
          @for (exercise of group.exercises; track exercise.id) {
            <option [value]="exercise.id" [selected]="exercise.id === selectedId()">
              {{ describe(exercise) }}
            </option>
          }
        </optgroup>
      }
    </select>
  `,
  styles: `
    :host {
      display: grid;
      gap: 0.375rem;
    }

    select {
      width: 100%;
      min-height: 2.75rem;
      padding: 0.5rem 0.75rem;
      border: 1px solid var(--border-strong);
      border-radius: 4px;
      background: var(--surface);
      color: var(--text);
      font: inherit;
      font-weight: 500;
    }

    /* Matches the progress page breakpoint where the full exercise list returns. */
    @media (width >= 56rem) {
      :host {
        display: none;
      }
    }

    select:focus-visible {
      outline: 2px solid var(--accent);
      outline-offset: 2px;
    }
  `,
})
export class ExercisePicker {
  private readonly router = inject(Router);

  readonly groups = input.required<ExerciseGroup[]>();
  readonly selectedId = input<string>();
  /** Sessions that look copy-pasted, per exercise id. */
  readonly copies = input<ReadonlyMap<string, number>>(new Map());

  protected describe(exercise: ExerciseSummary): string {
    const copies = this.copies().get(exercise.id);
    const parts = [exercise.name, TREND_LABELS[exercise.trend.status]];
    if (copies) {
      parts.push(`${copies} possible copies`);
    }
    return parts.join(' · ');
  }

  protected open(id: string): void {
    void this.router.navigate(['/progress', id]);
  }
}
