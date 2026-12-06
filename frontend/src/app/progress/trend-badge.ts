import { Component, computed, input } from '@angular/core';
import { TrendStatus } from './progression.models';

export const TREND_LABELS: Record<TrendStatus, string> = {
  PROGRESSING: 'Progressing',
  PLATEAU: 'Plateau',
  INSUFFICIENT_DATA: 'Not enough data',
  INACTIVE: 'Inactive',
};

/** Trend state as a coloured glyph + monospace label, never colour alone. */
@Component({
  selector: 'app-trend-badge',
  template: `
    <svg viewBox="0 0 16 16" width="12" height="12" aria-hidden="true">
      @switch (status()) {
        @case ('PROGRESSING') {
          <path d="M3 12 L12 3 M6 3 H12 V9" />
        }
        @case ('PLATEAU') {
          <path d="M3 8 H13 M3 4.5 H13 M3 11.5 H13" />
        }
        @case ('INACTIVE') {
          <path d="M5.5 4 V12 M10.5 4 V12" />
        }
        @default {
          <path d="M4 8 H12" />
        }
      }
    </svg>
    {{ label() }}
  `,
  styles: `
    :host {
      display: inline-flex;
      align-items: center;
      gap: 0.375rem;
      padding: 0.125rem 0.4375rem 0.125rem 0.3125rem;
      border: 1px solid var(--border-strong);
      border-radius: 2px;
      font-family: var(--font-mono);
      font-size: 0.6875rem;
      font-weight: 500;
      letter-spacing: 0.06em;
      text-transform: uppercase;
      white-space: nowrap;
      color: var(--text);
      --signal: var(--neutral);
    }
    :host([data-status='PROGRESSING']) {
      --signal: var(--good);
    }
    :host([data-status='PLATEAU']) {
      --signal: var(--warning);
    }
    :host([data-status='INACTIVE']),
    :host([data-status='INSUFFICIENT_DATA']) {
      color: var(--text-muted);
    }
    svg {
      color: var(--signal);
    }
    path {
      fill: none;
      stroke: currentColor;
      stroke-width: 2.25;
      stroke-linecap: round;
      stroke-linejoin: round;
    }
  `,
  host: { '[attr.data-status]': 'status()' },
})
export class TrendBadge {
  readonly status = input.required<TrendStatus>();
  protected readonly label = computed(() => TREND_LABELS[this.status()]);
}
