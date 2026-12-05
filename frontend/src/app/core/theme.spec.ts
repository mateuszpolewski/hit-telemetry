import { TestBed } from '@angular/core/testing';
import { Theme, THEME_STORAGE_KEY } from './theme';

describe('Theme', () => {
  const root = document.documentElement;

  afterEach(() => {
    delete root.dataset['theme'];
    localStorage.clear();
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
});
