import { Component, computed, input } from '@angular/core';
import { TrendStatus } from './progression.models';

const LABELS: Record<TrendStatus, string> = {
  PROGRESSING: 'Progressing',
  PLATEAU: 'Plateau',
  INSUFFICIENT_DATA: 'Not enough data',
  INACTIVE: 'Inactive',
};

/** Trend state as icon + label, never colour alone. */
@Component({
  selector: 'app-trend-badge',
  template: `
    <svg viewBox="0 0 16 16" width="14" height="14" aria-hidden="true">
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
      gap: 0.3rem;
      padding: 0.125rem 0.5rem;
      border-radius: 999px;
      font-size: 0.8125rem;
      font-weight: 600;
      white-space: nowrap;
      background: var(--neutral-bg);
      color: var(--neutral-fg);
    }
    :host([data-status='PROGRESSING']) {
      background: var(--success-bg);
      color: var(--success-fg);
    }
    :host([data-status='PLATEAU']) {
      background: var(--warning-bg);
      color: var(--warning-fg);
    }
    path {
      fill: none;
      stroke: currentColor;
      stroke-width: 2;
      stroke-linecap: round;
      stroke-linejoin: round;
    }
  `,
  host: { '[attr.data-status]': 'status()' },
})
export class TrendBadge {
  readonly status = input.required<TrendStatus>();
  protected readonly label = computed(() => LABELS[this.status()]);
}
