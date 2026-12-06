import { DatePipe, DecimalPipe } from '@angular/common';
import {
  Component,
  computed,
  effect,
  ElementRef,
  inject,
  input,
  linkedSignal,
  output,
  signal,
  viewChild,
} from '@angular/core';
import { form, FormField, required, submit, validate } from '@angular/forms/signals';
import { errorMessage } from '../shared/problem-detail';
import { ExerciseProgression } from './progression.models';
import { PerformedRangeResult } from './session.models';
import { SessionsApi } from './sessions-api';

type Mode = 'exclude' | 'include';

interface RangeForm {
  from: string;
  to: string;
  mode: Mode;
}

export interface RangeApplied {
  mode: Mode;
  result: PerformedRangeResult;
}

/**
 * Modal for marking one exercise's sessions in a date range as not performed (e.g. weeks copied
 * forward in the tracking app) or counting them again. Previews the affected sessions before applying.
 * Opens whenever `exercise` is set; emits `closed` when dismissed and `applied` after the server
 * accepted the change.
 */
@Component({
  selector: 'app-exclude-range-dialog',
  imports: [DatePipe, DecimalPipe, FormField],
  templateUrl: './exclude-range-dialog.html',
  styleUrl: './exclude-range-dialog.scss',
})
export class ExcludeRangeDialog {
  private readonly api = inject(SessionsApi);

  readonly exercise = input<ExerciseProgression | null>(null);
  readonly closed = output<void>();
  readonly applied = output<RangeApplied>();

  private readonly dialog = viewChild.required<ElementRef<HTMLDialogElement>>('dialog');

  protected readonly model = linkedSignal<ExerciseProgression | null, RangeForm>({
    source: this.exercise,
    computation: () => ({ from: '', to: '', mode: 'exclude' }),
  });
  protected readonly rangeForm = form(this.model, (path) => {
    required(path.from, { message: 'Pick the first date' });
    required(path.to, { message: 'Pick the last date' });
    validate(path.to, ({ value, valueOf }) => {
      const from = valueOf(path.from);
      return from && value() && value() < from
        ? { kind: 'range', message: 'The last date cannot be before the first' }
        : undefined;
    });
  });

  /** Sessions of the exercise inside the chosen range; ISO dates compare correctly as strings. */
  protected readonly inRange = computed(() => {
    const { from, to } = this.model();
    if (!from || !to || to < from) {
      return [];
    }
    return (this.exercise()?.sessions ?? []).filter((s) => s.date >= from && s.date <= to);
  });

  /** Sessions whose flag would actually change. */
  protected readonly changing = computed(() => {
    const performed = this.model().mode === 'include';
    return this.inRange().filter((s) => s.performed !== performed).length;
  });

  protected readonly applyError = signal<string | null>(null);

  constructor() {
    effect(() => {
      const dialog = this.dialog().nativeElement;
      if (this.exercise() && !dialog.open) {
        this.applyError.set(null);
        dialog.showModal();
      } else if (!this.exercise() && dialog.open) {
        dialog.close();
      }
    });
  }

  protected apply(event: Event): void {
    event.preventDefault();
    const exercise = this.exercise();
    if (!exercise || this.changing() === 0) {
      return;
    }
    this.applyError.set(null);
    void submit(this.rangeForm, async () => {
      const { from, to, mode } = this.model();
      try {
        const result = await this.api.setPerformedInRange(exercise.id, {
          from,
          to,
          performed: mode === 'include',
        });
        this.applied.emit({ mode, result });
        this.close();
      } catch (error) {
        this.applyError.set(`Could not apply: ${errorMessage(error)}`);
      }
      return undefined;
    });
  }

  protected close(event?: Event): void {
    event?.preventDefault();
    this.rangeForm().reset();
    this.closed.emit();
  }
}
