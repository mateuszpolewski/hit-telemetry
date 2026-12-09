import { DatePipe, DecimalPipe } from '@angular/common';
import { httpResource } from '@angular/common/http';
import { Component, computed, inject, input, linkedSignal, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { DaysAgoPipe } from '../shared/days-ago';
import { errorMessage, isMissing } from '../shared/problem-detail';
import { ConfirmedRunNote } from './confirmed-run-note';
import { CopyMarker } from './copy-marker';
import { ExercisePicker } from './exercise-picker';
import { CopySuggestionNotice } from './copy-suggestion-notice';
import {
  COPY_DISMISSALS_URL,
  COPY_SUGGESTIONS_URL,
  CopySuggestion,
  CopySuggestionsApi,
  DismissedRun,
} from './copy-suggestions';
import {
  EXERCISES_URL,
  ExerciseProgression,
  ExerciseSummary,
  progressionUrl,
  SessionPoint,
} from './progression.models';
import { ExcludeRangeDialog, RangeApplied } from './exclude-range-dialog';
import { RecordHistory } from './record-history';
import { SessionDrawer } from './session-drawer';
import { TrendBadge } from './trend-badge';
import { ChartPoint, TrendChart } from './trend-chart';

@Component({
  selector: 'app-progress-page',
  imports: [
    ConfirmedRunNote,
    CopyMarker,
    CopySuggestionNotice,
    DatePipe,
    DaysAgoPipe,
    DecimalPipe,
    ExcludeRangeDialog,
    ExercisePicker,
    RecordHistory,
    RouterLink,
    SessionDrawer,
    TrendBadge,
    TrendChart,
  ],
  templateUrl: './progress-page.html',
  styleUrl: './progress-page.scss',
})
export class ProgressPage {
  private readonly copyApi = inject(CopySuggestionsApi);

  /** Route parameter; without it the most recently trained exercise is shown. */
  readonly exerciseId = input<string>();

  protected readonly exercises = httpResource<ExerciseSummary[]>(() => EXERCISES_URL);

  /** Reference for "4 days ago"; a visit rarely spans midnight, so it is not kept ticking. */
  protected readonly now = new Date();

  /** Exercises still being trained, then those dropped or swapped (the API already sorts them last). */
  protected readonly exerciseGroups = computed(() => {
    const all = this.exercises.hasValue() ? this.exercises.value() : [];
    const isInactive = (e: ExerciseSummary) => e.trend.status === 'INACTIVE';
    return [
      { heading: 'Exercises', exercises: all.filter((e) => !isInactive(e)) },
      { heading: 'Not trained recently', exercises: all.filter(isInactive) },
    ].filter((group) => group.exercises.length > 0);
  });

  /** Suspected copy-paste runs; a failed load only hides them, the page works without. */
  protected readonly copySuggestions = httpResource<CopySuggestion[]>(() => COPY_SUGGESTIONS_URL);

  /** Runs confirmed as real; like the suggestions, a failed load only hides them. */
  protected readonly dismissedRuns = httpResource<DismissedRun[]>(() => COPY_DISMISSALS_URL);

  /** Copies awaiting review per exercise id, for the list marker. */
  protected readonly copiesByExercise = computed(() => {
    const counts = new Map<string, number>();
    for (const s of this.copySuggestions.hasValue() ? this.copySuggestions.value() : []) {
      counts.set(s.exerciseId, (counts.get(s.exerciseId) ?? 0) + s.sessionCount);
    }
    return counts;
  });

  protected readonly selectedId = computed(() => {
    const fromRoute = this.exerciseId();
    if (fromRoute) {
      return fromRoute;
    }
    return this.exercises.hasValue() ? this.exercises.value()[0]?.id : undefined;
  });

  protected readonly progression = httpResource<ExerciseProgression>(() => {
    const id = this.selectedId();
    return id ? progressionUrl(id) : undefined;
  });

  /** Keeps the previous exercise on screen (dimmed) while the next one loads. */
  protected readonly shown = linkedSignal<ExerciseProgression | undefined, ExerciseProgression | undefined>({
    source: () => (this.progression.hasValue() ? this.progression.value() : undefined),
    computation: (next, previous) => next ?? previous?.value,
  });

  /** Shared crosshair position across the three charts; reset when the exercise changes. */
  protected readonly activeIndex = linkedSignal<string | undefined, number | null>({
    source: this.selectedId,
    computation: () => null,
  });

  protected readonly showTable = signal(false);
  protected readonly openSessionId = signal<string | null>(null);
  protected readonly excluding = signal(false);
  /** Range to prefill when the exclude dialog opens from a suggestion. */
  protected readonly excludeRange = signal<{ from: string; to: string } | null>(null);

  protected readonly shownSuggestions = computed(() => {
    const id = this.shown()?.id;
    return (this.copySuggestions.hasValue() ? this.copySuggestions.value() : []).filter(
      (s) => s.exerciseId === id,
    );
  });

  protected readonly shownDismissals = computed(() => {
    const id = this.shown()?.id;
    return (this.dismissedRuns.hasValue() ? this.dismissedRuns.value() : []).filter(
      (run) => run.exerciseId === id,
    );
  });

  protected readonly dismissing = signal<CopySuggestion | null>(null);
  /** The confirmation being withdrawn; blocks other confirmation changes like `dismissing`. */
  protected readonly undoing = signal<DismissedRun | null>(null);
  /** The run just confirmed as real; only its notice animates away, not those left behind on navigation. */
  protected readonly dismissed = signal<CopySuggestion | null>(null);
  /** Failed "They were real" or "Suggest again" request, cleared when another exercise is selected. */
  protected readonly dismissError = linkedSignal<string | undefined, string | null>({
    source: this.selectedId,
    computation: () => null,
  });

  /** Outcome of the last range exclusion, shown until another exercise is selected. */
  protected readonly rangeMessage = linkedSignal<string | undefined, string | null>({
    source: this.selectedId,
    computation: () => null,
  });

  protected readonly e1rmPoints = computed(() =>
    this.chartPoints((s) => s.e1rmKg, (s) => s.personalRecord),
  );
  protected readonly weightPoints = computed(() => this.chartPoints((s) => s.weightKg));
  protected readonly tutPoints = computed(() => this.chartPoints((s) => s.tutSeconds));
  protected readonly hasTut = computed(() => this.tutPoints().some((p) => p.value !== null));

  /** Counts and dates cover performed sessions; the rest stay on the charts as gaps so they can be reopened. */
  protected readonly stats = computed(() => {
    const sessions = (this.shown()?.sessions ?? []).filter((s) => s.performed);
    const rated = sessions.filter((s) => s.e1rmKg !== null);
    const first = rated.at(0);
    const latest = rated.at(-1);
    return {
      sessionCount: sessions.length,
      lastDate: sessions.at(-1)?.date ?? null,
      latest: latest?.e1rmKg ?? null,
      change: first && latest && first !== latest ? latest.e1rmKg! - first.e1rmKg! : null,
      firstDate: first?.date ?? null,
      records: sessions.filter((s) => s.personalRecord).length,
    };
  });

  protected openSessionAt(index: number): void {
    const session = this.shown()?.sessions[index];
    if (session) {
      this.openSessionId.set(session.sessionId);
    }
  }

  protected onSessionSaved(): void {
    this.progression.reload();
    this.exercises.reload();
    this.copySuggestions.reload();
  }

  protected openExclude(range: { from: string; to: string } | null = null): void {
    this.excludeRange.set(range);
    this.excluding.set(true);
  }

  protected async dismiss(suggestion: CopySuggestion): Promise<void> {
    this.dismissing.set(suggestion);
    this.dismissError.set(null);
    try {
      await this.copyApi.dismiss(suggestion);
      this.dismissed.set(suggestion);
      this.copySuggestions.reload();
      this.dismissedRuns.reload();
    } catch (error) {
      this.dismissError.set(`Could not save: ${errorMessage(error)}`);
    } finally {
      this.dismissing.set(null);
    }
  }

  protected async undoDismissal(run: DismissedRun): Promise<void> {
    this.undoing.set(run);
    this.dismissError.set(null);
    try {
      await this.copyApi.undo(run);
      this.dismissed.set(null);
      this.copySuggestions.reload();
      this.dismissedRuns.reload();
    } catch (error) {
      this.dismissError.set(`Could not save: ${errorMessage(error)}`);
    } finally {
      this.undoing.set(null);
    }
  }

  protected onRangeApplied({ mode, result }: RangeApplied): void {
    const sessions = `${result.updatedSessions} ${result.updatedSessions === 1 ? 'session' : 'sessions'}`;
    this.rangeMessage.set(
      mode === 'exclude' ? `Excluded ${sessions}.` : `${sessions} counted as performed again.`,
    );
    this.onSessionSaved();
  }

  protected readonly isMissing = isMissing;

  protected describe(error: unknown): string {
    return errorMessage(error);
  }

  private chartPoints(
    value: (s: SessionPoint) => number | null,
    marked: (s: SessionPoint) => boolean = () => false,
  ): ChartPoint[] {
    return (this.shown()?.sessions ?? []).map((s) => ({
      date: s.date,
      value: s.performed ? value(s) : null,
      marked: marked(s),
    }));
  }
}
