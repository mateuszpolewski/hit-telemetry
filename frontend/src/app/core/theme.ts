import { DOCUMENT } from '@angular/common';
import { inject, Injectable, signal } from '@angular/core';

export type ColorScheme = 'dark' | 'light';

/** Also read by the inline script in index.html, which applies the choice before the app boots. */
export const THEME_STORAGE_KEY = 'hit-telemetry.theme';

/**
 * Dark is the instrument panel's default whatever the system prefers; light is an explicit choice, kept in
 * local storage and applied as `data-theme="light"` on the root element, which switches `color-scheme` and with
 * it every `light-dark()` token in styles.scss.
 */
@Injectable({ providedIn: 'root' })
export class Theme {
  private readonly root = inject(DOCUMENT).documentElement;

  readonly scheme = signal<ColorScheme>(this.root.dataset['theme'] === 'light' ? 'light' : 'dark');

  toggle(): void {
    const next: ColorScheme = this.scheme() === 'dark' ? 'light' : 'dark';
    this.scheme.set(next);
    if (next === 'light') {
      this.root.dataset['theme'] = 'light';
    } else {
      delete this.root.dataset['theme'];
    }
    try {
      localStorage.setItem(THEME_STORAGE_KEY, next);
    } catch {
      // Storage can be unavailable (private mode, blocked cookies); the choice then lasts for this page only.
    }
  }
}
