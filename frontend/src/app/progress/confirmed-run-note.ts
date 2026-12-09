import { DatePipe } from '@angular/common';
import { Component, input, output } from '@angular/core';
import { DismissedRun } from './copy-suggestions';

/** Quiet note for a copy-paste run confirmed as real, with a way to take the confirmation back. */
@Component({
  selector: 'app-confirmed-run-note',
  imports: [DatePipe],
  template: `
    @let r = run();
    <div class="note">
      <svg viewBox="0 0 16 16" width="16" height="16" aria-hidden="true">
        <path d="M3 8.5 L6.5 12 L13 4.5" />
      </svg>
      <p>
        Sessions repeating the {{ r.originalDate | date: 'mediumDate' }} workout, through
        {{ r.to | date: 'mediumDate' }}, were confirmed as real.
      </p>
      <button type="button" [disabled]="busy()" (click)="undo.emit()">
        {{ saving() ? 'Saving…' : 'Suggest again' }}
      </button>
    </div>
  `,
  styles: `
    :host {
      display: block;
    }

    .note {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 0.5rem 0.75rem;
      padding: 0.5rem 0.75rem 0.5rem 1rem;
      border: 1px solid var(--border);
      border-left: 2px solid var(--neutral);
      border-radius: var(--radius);
      font-size: 0.8125rem;
      color: var(--text-muted);
    }

    svg {
      flex: none;
      color: var(--neutral);
    }

    path {
      fill: none;
      stroke: currentColor;
      stroke-width: 1.75;
      stroke-linecap: round;
      stroke-linejoin: round;
    }

    p {
      flex: 1 1 16rem;
      margin: 0;
    }

    button {
      font-size: 0.75rem;
    }
  `,
})
export class ConfirmedRunNote {
  readonly run = input.required<DismissedRun>();
  /** Disables the action while any confirmation change is in flight. */
  readonly busy = input(false);
  /** This run's undo is in flight. */
  readonly saving = input(false);
  readonly undo = output<void>();
}
