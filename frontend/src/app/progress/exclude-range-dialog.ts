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
  untracked,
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
  /** Dates to start with, e.g. from a copy-paste suggestion; empty otherwise. */
  readonly initialRange = input<{ from: string; to: string } | null>(null);
  readonly closed = output<void>();
  readonly applied = output<RangeApplied>();

  protected readonly modes: readonly { value: Mode; label: string; unavailableReason: string }[] = [
    { value: 'exclude', label: 'Mark as not performed', unavailableReason: 'all already excluded' },
    { value: 'include', label: 'Count as performed again', unavailableReason: 'nothing excluded in this range' },
  ];

  private readonly dialog = viewChild.required<ElementRef<HTMLDialogElement>>('dialog');

  /**
   * The exercise on screen. It outlives `exercise` while the dialog plays its closing transition, so the
   * content does not blank out as it fades away.
   */
  protected readonly shown = linkedSignal<ExerciseProgression | null, ExerciseProgression | null>({
    source: this.exercise,
    computation: (next, previous) => next ?? previous?.value ?? null,
  });

  /** Reset on every opening; kept as it was while closing. */
  protected readonly model = linkedSignal<ExerciseProgression | null, RangeForm>({
    source: this.exercise,
    computation: (exercise, previous) =>
      exercise === null && previous ? previous.value : { from: '', to: '', ...untracked(this.initialRange) },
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
    return (this.shown()?.sessions ?? []).filter((s) => s.date >= from && s.date <= to);
  });

  /** How many sessions in range each action would change. */
  protected readonly counts = computed<Record<Mode, number>>(() => {
    const excluded = this.inRange().filter((s) => !s.performed).length;
    return { exclude: this.inRange().length - excluded, include: excluded };
  });

  /**
   * The chosen action. Starts as exclude for each opened exercise and switches by itself when the
   * range has nothing for the current action but something for the other (e.g. a range that was
   * excluded before selects "count again").
   */
  protected readonly mode = linkedSignal<
    { exercise: ExerciseProgression | null; counts: Record<Mode, number> },
    Mode
  >({
    source: () => ({ exercise: this.exercise(), counts: this.counts() }),
    computation: ({ exercise, counts }, previous) => {
      if (exercise === null) {
        return previous?.value ?? 'exclude';
      }
      const current = previous && previous.source.exercise === exercise ? previous.value : 'exclude';
      const other: Mode = current === 'exclude' ? 'include' : 'exclude';
      return counts[current] === 0 && counts[other] > 0 ? other : current;
    },
  });

  /** An action is unavailable only when the range has sessions but none it would change. */
  protected unavailable(mode: Mode): boolean {
    return this.inRange().length > 0 && this.counts()[mode] === 0;
  }

  /** Sessions whose flag would actually change. */
  protected readonly changing = computed(() => this.counts()[this.mode()]);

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
      const { from, to } = this.model();
      const mode = this.mode();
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
