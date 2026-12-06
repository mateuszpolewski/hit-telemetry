import { TestBed } from '@angular/core/testing';
import { Theme, THEME_STORAGE_KEY } from './theme';

describe('Theme', () => {
  const root = document.documentElement;

  afterEach(() => {
    delete root.dataset['theme'];
    localStorage.clear();
    vi.unstubAllGlobals();
    Reflect.deleteProperty(document, 'startViewTransition');
  });

  it('is dark unless light was applied before the app booted', () => {
    expect(TestBed.inject(Theme).scheme()).toBe('dark');
  });

  it('picks up a light theme applied by index.html', () => {
    root.dataset['theme'] = 'light';

    expect(TestBed.inject(Theme).scheme()).toBe('light');
  });

  it('toggles the root attribute and remembers the choice', () => {
    const theme = TestBed.inject(Theme);

    theme.toggle();
    expect(theme.scheme()).toBe('light');
    expect(root.dataset['theme']).toBe('light');
    expect(localStorage.getItem(THEME_STORAGE_KEY)).toBe('light');

    theme.toggle();
    expect(theme.scheme()).toBe('dark');
    expect(root.dataset['theme']).toBeUndefined();
    expect(localStorage.getItem(THEME_STORAGE_KEY)).toBe('dark');
  });

  it('spreads the new theme from the click when the browser can animate it', async () => {
    let update: (() => void) | undefined;
    let finish!: () => void;
    Object.assign(document, {
      startViewTransition: (callback: () => void) => {
        update = callback;
        return { ready: Promise.resolve(), finished: new Promise<void>((resolve) => (finish = resolve)) };
      },
    });
    vi.stubGlobal('matchMedia', () => ({ matches: false }));
    const theme = TestBed.inject(Theme);

    theme.toggle(new MouseEvent('click', { clientX: 40, clientY: 20 }));
    expect(root.classList).toContain('theme-transition');
    expect(root.style.getPropertyValue('--reveal-x')).toBe('40px');
    expect(theme.scheme()).toBe('dark');

    update!();
    expect(theme.scheme()).toBe('light');
    finish();
    await vi.waitFor(() => expect(root.classList).not.toContain('theme-transition'));
  });

  it('counts every click even while an animated switch is still running', () => {
    const updates: (() => void)[] = [];
    Object.assign(document, {
      startViewTransition: (callback: () => void) => {
        updates.push(callback);
        return { ready: Promise.resolve(), finished: new Promise<void>(() => undefined) };
      },
    });
    vi.stubGlobal('matchMedia', () => ({ matches: false }));
    const theme = TestBed.inject(Theme);

    theme.toggle(new MouseEvent('click'));
    theme.toggle(new MouseEvent('click'));
    theme.toggle(new MouseEvent('click'));
    updates.forEach((update) => update());

    expect(theme.scheme()).toBe('light');
    root.classList.remove('theme-transition');
  });

  it('switches at once when motion is reduced', () => {
    const start = vi.fn();
    Object.assign(document, { startViewTransition: start });
    vi.stubGlobal('matchMedia', () => ({ matches: true }));
    const theme = TestBed.inject(Theme);

    theme.toggle(new MouseEvent('click'));

    expect(start).not.toHaveBeenCalled();
    expect(theme.scheme()).toBe('light');
  });
});
