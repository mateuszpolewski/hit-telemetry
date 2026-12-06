import { DOCUMENT } from '@angular/common';
import { ApplicationRef, inject, Injectable, signal } from '@angular/core';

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
  private readonly document = inject(DOCUMENT);
  private readonly appRef = inject(ApplicationRef);
  private readonly root = this.document.documentElement;

  readonly scheme = signal<ColorScheme>(this.root.dataset['theme'] === 'light' ? 'light' : 'dark');

  /** Where the last toggle is heading; ahead of `scheme` while an animated switch has not applied yet. */
  private target = this.scheme();

  /**
   * Switches between dark and light. Given the click that asked for it, the new theme spreads in a circle
   * from that point (motion.scss), where the browser supports view transitions and motion is welcome.
   */
  toggle(trigger?: MouseEvent): void {
    const next: ColorScheme = this.target === 'dark' ? 'light' : 'dark';
    this.target = next;
    const view = this.document.defaultView;
    if (
      !trigger ||
      !view ||
      typeof this.document.startViewTransition !== 'function' ||
      view.matchMedia('(prefers-reduced-motion: reduce)').matches
    ) {
      this.apply(next);
      return;
    }
    // A keyboard "click" has no pointer position; spread from the centre of the button instead.
    const target = trigger.currentTarget as Element | null;
    const box = target?.getBoundingClientRect();
    const x = trigger.clientX || (box ? box.left + box.width / 2 : 0);
    const y = trigger.clientY || (box ? box.top + box.height / 2 : 0);
    const radius = Math.hypot(Math.max(x, view.innerWidth - x), Math.max(y, view.innerHeight - y));
    this.root.style.setProperty('--reveal-x', `${x}px`);
    this.root.style.setProperty('--reveal-y', `${y}px`);
    this.root.style.setProperty('--reveal-radius', `${radius}px`);
    this.root.classList.add('theme-transition');
    const transition = this.document.startViewTransition(() => {
      this.apply(next);
      // Render the toggle's new icon now: the browser pauses frames until this callback returns, so the
      // new snapshot would otherwise still show the old one.
      this.appRef.tick();
    });
    // A second click while this one runs skips it, which rejects `ready`; the theme is applied either way.
    transition.ready.catch(() => undefined);
    void transition.finished.finally(() => this.root.classList.remove('theme-transition'));
  }

  private apply(next: ColorScheme): void {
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
