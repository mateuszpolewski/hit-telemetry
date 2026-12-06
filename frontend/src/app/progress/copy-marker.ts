import { Component, input } from '@angular/core';

/** Small icon in the exercise list for an exercise with sessions that look copy-pasted. */
@Component({
  selector: 'app-copy-marker',
  template: `
    <svg viewBox="0 0 16 16" width="12" height="12" aria-hidden="true">
      <path d="M5.5 5.5 H13.5 V13.5 H5.5 Z M10.5 5.5 V2.5 H2.5 V10.5 H5.5" />
    </svg>
    <span class="visually-hidden">{{ count() }} possible copies ·</span>
  `,
  styles: `
    :host {
      margin-right: 0.375rem;
      color: var(--accent-text);
      vertical-align: -1px;
    }

    path {
      fill: none;
      stroke: currentColor;
      stroke-width: 1.75;
      stroke-linejoin: round;
    }
  `,
  host: { '[attr.title]': "count() + ' sessions look copy-pasted'" },
})
export class CopyMarker {
  readonly count = input.required<number>();
}
