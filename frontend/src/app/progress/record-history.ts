import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, computed, input, linkedSignal, output } from '@angular/core';
import { SessionPoint } from './progression.models';

/** One step of the record history: the baseline session or a personal record. */
export interface RecordEntry {
  session: SessionPoint;
  /** e1RM gained over the previous record (or the baseline); null for the baseline itself. */
  gainKg: number | null;
  /** Rated sessions it took to beat the previous record, this one included; null for the baseline. */
  sessionsTaken: number | null;
}

/**
 * The baseline and every personal record, newest first. Follows the server's rules: the first rated session
 * is the baseline and each record carries the `personalRecord` flag; sessions without an e1RM are not rated.
 */
export function recordHistory(sessions: readonly SessionPoint[]): RecordEntry[] {
  const entries: RecordEntry[] = [];
  let previous: SessionPoint | undefined;
  let rated = 0;
  for (const session of sessions) {
    if (!session.performed || session.e1rmKg === null) {
      continue;
    }
    rated++;
    if (!previous) {
      entries.push({ session, gainKg: null, sessionsTaken: null });
    } else if (session.personalRecord) {
      entries.push({ session, gainKg: session.e1rmKg - previous.e1rmKg!, sessionsTaken: rated });
    } else {
      continue;
    }
    previous = session;
    rated = 0;
  }
  return entries.reverse();
}

/** Newest records shown before "Show all". */
const COLLAPSED_ROWS = 5;

/** Table of an exercise's personal records with the gain each brought; a date opens that session. */
@Component({
  selector: 'app-record-history',
  imports: [DatePipe, DecimalPipe],
  template: `
    <section aria-labelledby="record-history-title">
      <header>
        <h2 id="record-history-title">Record history</h2>
        <span class="count">
          {{ records() }} {{ records() === 1 ? 'personal record' : 'personal records' }}
        </span>
      </header>
      @if (entries().length === 0) {
        <p class="muted empty">No session with an e1RM yet.</p>
      } @else if (records() === 0) {
        <p class="muted empty">
          No record beyond the baseline of {{ entries()[0].session.e1rmKg | number: '1.0-1' }} kg
          yet.
        </p>
      } @else {
        <div class="table-scroll">
          <table>
            <thead>
              <tr>
                <th scope="col">Date</th>
                <th scope="col" class="num">Set</th>
                <th scope="col" class="num">e1RM</th>
                <th scope="col" class="num">Gain</th>
                <th scope="col" class="num took">Took</th>
              </tr>
            </thead>
            <tbody>
              @for (entry of visible(); track entry.session.sessionId) {
                <tr [class.baseline]="entry.gainKg === null">
                  <td>
                    <button
                      type="button"
                      class="link-button"
                      (click)="open.emit(entry.session.sessionId)"
                    >
                      {{ entry.session.date | date: 'mediumDate' }}
                    </button>
                  </td>
                  <td class="num">
                    {{ entry.session.weightKg | number: '1.0-2'
                    }}<span class="set-unit"> kg</span> × {{ entry.session.reps }}
                  </td>
                  <td class="num">{{ entry.session.e1rmKg | number: '1.0-1' }} kg</td>
                  @if (entry.gainKg === null) {
                    <td class="num muted">Baseline</td>
                    <td class="took"></td>
                  } @else {
                    <td class="num">
                      <span class="gain">+{{ entry.gainKg | number: '1.1-1' }} kg</span>
                      <span class="took-inline muted">{{ took(entry) }}</span>
                    </td>
                    <td class="num muted took">{{ took(entry) }}</td>
                  }
                </tr>
              }
            </tbody>
          </table>
        </div>
        @if (entries().length > collapsedRows) {
          <button type="button" class="toggle" (click)="expanded.set(!expanded())">
            {{ expanded() ? 'Show latest only' : 'Show all ' + entries().length }}
          </button>
        }
      }
    </section>
  `,
  styles: `
    :host {
      display: block;
      container-type: inline-size;
    }

    section {
      display: grid;
      gap: 0.5rem;
      justify-items: start;
    }

    header {
      display: flex;
      justify-content: space-between;
      align-items: baseline;
      gap: 1rem;
      justify-self: stretch;
    }

    h2,
    .count {
      margin: 0;
      font-family: var(--font-mono);
      font-size: 0.6875rem;
      font-weight: 500;
      letter-spacing: 0.08em;
      text-transform: uppercase;
      color: var(--text-muted);
    }

    .count {
      letter-spacing: 0.02em;
      text-transform: none;
    }

    .table-scroll {
      justify-self: stretch;
    }

    th,
    td {
      white-space: nowrap;
    }

    .num {
      text-align: right;
      font-family: var(--font-mono);
    }

    .gain {
      color: var(--good);
    }

    .took-inline {
      display: none;
    }

    /* Narrow panels: "Took" moves under the gain so the table fits without scrolling sideways. */
    @container (width < 34rem) {
      th,
      td {
        padding-inline: 0.375rem;
      }

      .took,
      .set-unit {
        display: none;
      }

      .took-inline {
        display: block;
        font-size: 0.75rem;
      }
    }

    .baseline td {
      color: var(--text-muted);
    }

    .empty,
    .toggle {
      font-size: 0.8125rem;
    }

    .empty {
      margin: 0;
    }
  `,
})
export class RecordHistory {
  /** The exercise's sessions in chronological order, as the progression API returns them. */
  readonly sessions = input.required<readonly SessionPoint[]>();
  /** Session id whose date was selected. */
  readonly open = output<string>();

  protected readonly collapsedRows = COLLAPSED_ROWS;
  protected readonly entries = computed(() => recordHistory(this.sessions()));
  protected readonly records = computed(() => Math.max(this.entries().length - 1, 0));
  /** Collapses again when another exercise's sessions arrive. */
  protected readonly expanded = linkedSignal({ source: this.sessions, computation: () => false });
  protected took(entry: RecordEntry): string {
    return `${entry.sessionsTaken} ${entry.sessionsTaken === 1 ? 'session' : 'sessions'}`;
  }

  protected readonly visible = computed(() =>
    this.expanded() ? this.entries() : this.entries().slice(0, COLLAPSED_ROWS),
  );
}
