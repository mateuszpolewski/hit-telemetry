import { DatePipe, DecimalPipe } from '@angular/common';
import { httpResource } from '@angular/common/http';
import {
  afterRenderEffect,
  Component,
  effect,
  ElementRef,
  inject,
  input,
  linkedSignal,
  output,
  signal,
  viewChild,
} from '@angular/core';
import { applyEach, form, FormField, max, maxLength, min, submit } from '@angular/forms/signals';
import { errorMessage } from '../shared/problem-detail';
import { MAX_NOTES_LENGTH, MAX_TUT_SECONDS, SessionDetail, sessionUrl, SetDetail } from './session.models';
import { SessionsApi } from './sessions-api';

interface SessionForm {
  notes: string;
  sets: { id: string; tutSeconds: number | null; performed: boolean }[];
}

function toForm(session: SessionDetail | undefined): SessionForm {
  return {
    notes: session?.notes ?? '',
    sets: (session?.sets ?? []).map((set) => ({
      id: set.id,
      tutSeconds: set.tutSeconds,
      performed: set.performed,
    })),
  };
}

/**
 * Modal side drawer for one workout session: every set of the day with an editable TUT and a
 * "performed" flag (for sets logged but not done), and the post-workout notes. Opens whenever `sessionId` is set; emits `closed` when dismissed and `saved`
 * after changes reach the server.
 */
@Component({
  selector: 'app-session-drawer',
  imports: [DatePipe, DecimalPipe, FormField],
  templateUrl: './session-drawer.html',
  styleUrl: './session-drawer.scss',
})
export class SessionDrawer {
  private readonly api = inject(SessionsApi);

  readonly sessionId = input<string | null>(null);
  /** The exercise the drawer was opened from: its sets are highlighted and scrolled into view. */
  readonly focusExerciseId = input<string | null>(null);
  readonly closed = output<void>();
  readonly saved = output<void>();

  protected readonly maxNotes = MAX_NOTES_LENGTH;

  private readonly dialog = viewChild.required<ElementRef<HTMLDialogElement>>('dialog');

  protected readonly session = httpResource<SessionDetail>(() => {
    const id = this.sessionId();
    return id ? sessionUrl(id) : undefined;
  });

  /**
   * The session on screen. While the drawer slides out (no `sessionId`) it keeps the last one, so the
   * content does not blank out mid-transition; a newly opened session replaces it once loaded.
   */
  protected readonly loaded = linkedSignal<
    { id: string | null; value: SessionDetail | undefined },
    SessionDetail | undefined
  >({
    source: () => ({
      id: this.sessionId(),
      value: this.session.hasValue() ? this.session.value() : undefined,
    }),
    computation: ({ id, value }, previous) => (id === null ? previous?.value : value),
  });

  protected readonly model = linkedSignal(() => toForm(this.loaded()));
  protected readonly sessionForm = form(this.model, (path) => {
    maxLength(path.notes, MAX_NOTES_LENGTH, { message: `Keep notes under ${MAX_NOTES_LENGTH} characters` });
    applyEach(path.sets, (set) => {
      min(set.tutSeconds, 0, { message: 'TUT cannot be negative' });
      max(set.tutSeconds, MAX_TUT_SECONDS, { message: `TUT is at most ${MAX_TUT_SECONDS} seconds` });
    });
  });

  /** Session whose focused sets were already scrolled to, so later edits do not jump the view. */
  private scrolledTo: string | null = null;

  protected readonly saveError = signal<string | null>(null);
  protected readonly confirmingDiscard = signal(false);

  constructor() {
    effect(() => {
      const dialog = this.dialog().nativeElement;
      if (this.sessionId() && !dialog.open) {
        this.saveError.set(null);
        this.confirmingDiscard.set(false);
        this.scrolledTo = null;
        dialog.showModal();
      } else if (!this.sessionId() && dialog.open) {
        dialog.close();
      }
    });

    // A whole workout can list a dozen exercises; start where the athlete clicked.
    afterRenderEffect(() => {
      const session = this.loaded();
      if (
        !this.sessionId() ||
        !session ||
        !this.focusExerciseId() ||
        this.scrolledTo === session.id
      ) {
        return;
      }
      const focused = this.dialog().nativeElement.querySelector('.set.focus');
      if (focused) {
        focused.scrollIntoView({ block: 'center' });
        this.scrolledTo = session.id;
      }
    });
  }

  protected isFocused(set: SetDetail): boolean {
    return set.exerciseId === this.focusExerciseId();
  }

  protected setAt(index: number): SetDetail {
    return this.loaded()!.sets[index];
  }

  protected save(event: Event): void {
    event.preventDefault();
    const session = this.loaded();
    if (!session) {
      return;
    }
    this.saveError.set(null);
    void submit(this.sessionForm, async () => {
      const value = this.model();
      const notes = value.notes.trim();
      const tutBySetId = new Map(
        value.sets
          .filter((set, i) => set.tutSeconds !== session.sets[i].tutSeconds)
          .map((set) => [set.id, set.tutSeconds] as const),
      );
      const performedBySetId = new Map(
        value.sets
          .filter((set, i) => set.performed !== session.sets[i].performed)
          .map((set) => [set.id, set.performed] as const),
      );
      const notesChanged = notes !== (session.notes ?? '');
      if (!notesChanged && tutBySetId.size === 0 && performedBySetId.size === 0) {
        this.close();
        return undefined;
      }
      try {
        await this.api.save(session.id, {
          notes: notesChanged ? notes : undefined,
          tutBySetId,
          performedBySetId,
        });
        this.saved.emit();
        this.close();
      } catch (error) {
        this.saveError.set(`Could not save: ${errorMessage(error)}`);
      }
      return undefined;
    });
  }

  /** Esc or the close button: ask before throwing away unsaved edits. */
  protected requestClose(event?: Event): void {
    event?.preventDefault();
    if (this.sessionForm().dirty() && !this.confirmingDiscard()) {
      this.confirmingDiscard.set(true);
      return;
    }
    this.close();
  }

  protected close(): void {
    this.confirmingDiscard.set(false);
    this.sessionForm().reset();
    this.closed.emit();
  }

  protected describe(error: unknown): string {
    return errorMessage(error);
  }
}
