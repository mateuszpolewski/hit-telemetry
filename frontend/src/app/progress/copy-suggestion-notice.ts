import { DatePipe } from '@angular/common';
import { Component, input, output } from '@angular/core';
import { CopySuggestion, describeSets } from './copy-suggestions';

/** Notice for one suspected copy-paste run, with actions to review it for exclusion or confirm it as real. */
@Component({
  selector: 'app-copy-suggestion-notice',
  imports: [DatePipe],
  template: `
    @let s = suggestion();
    <div class="notice" role="status">
      <svg viewBox="0 0 16 16" width="18" height="18" aria-hidden="true">
        <path d="M5.5 5.5 H13.5 V13.5 H5.5 Z M10.5 5.5 V2.5 H2.5 V10.5 H5.5" />
      </svg>
      <div class="body">
        <p>
          <strong>Possible copy-paste.</strong>
          {{ s.sessionCount }} sessions from {{ s.from | date: 'mediumDate' }} to
          {{ s.to | date: 'mediumDate' }} repeat the {{ s.originalDate | date: 'mediumDate' }}
          workout exactly ({{ sets() }}). If you did not train them, exclude them so they stop
          counting.
        </p>
        <div class="actions">
          <button type="button" class="primary" (click)="review.emit()">
            Review and exclude…
          </button>
          <button type="button" [disabled]="busy()" (click)="dismiss.emit()">
            {{ saving() ? 'Saving…' : 'They were real' }}
          </button>
        </div>
      </div>
    </div>
  `,
  styles: `
    :host {
      display: block;
    }

    .notice {
      display: flex;
      gap: 0.75rem;
      align-items: flex-start;
      padding: 0.75rem 1rem;
      border: 1px solid var(--border);
      border-left: 2px solid var(--accent);
      border-radius: var(--radius);
      background: var(--surface);
      font-size: 0.875rem;
    }

    svg {
      flex: none;
      margin-top: 0.125rem;
      color: var(--accent-text);
    }

    path {
      fill: none;
      stroke: currentColor;
      stroke-width: 1.75;
      stroke-linejoin: round;
    }

    strong {
      margin-right: 0.25rem;
      font-family: var(--font-mono);
      font-size: 0.75rem;
      font-weight: 600;
      letter-spacing: 0.06em;
      text-transform: uppercase;
    }

    .body {
      display: grid;
      gap: 0.625rem;
    }

    .actions {
      display: flex;
      flex-wrap: wrap;
      gap: 0.5rem;
    }

    button {
      font-size: 0.8125rem;
    }
  `,
})
export class CopySuggestionNotice {
  readonly suggestion = input.required<CopySuggestion>();
  /** Disables "They were real" while any dismissal is in flight. */
  readonly busy = input(false);
  /** This suggestion's dismissal is in flight. */
  readonly saving = input(false);
  readonly review = output<void>();
  readonly dismiss = output<void>();

  protected sets(): string {
    return describeSets(this.suggestion().sets);
  }
}
