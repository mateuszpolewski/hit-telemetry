import { inject, LOCALE_ID, Pipe, PipeTransform } from '@angular/core';

const DAY_MS = 86_400_000;

/** Whole calendar days from an API date (YYYY-MM-DD) to the local calendar day of `now`; never negative. */
export function daysSince(date: string, now: Date): number {
  const today = Date.UTC(now.getFullYear(), now.getMonth(), now.getDate());
  return Math.max(0, Math.round((today - Date.parse(date)) / DAY_MS));
}

/**
 * "today", "yesterday", "4 days ago", then weeks from two weeks, months from two months and years from a year:
 * coarse on purpose, since a weekly HIT schedule makes the exact day count beyond two weeks just noise.
 * `narrow` gives the compact form ("4d ago", "3w ago") for dense lists.
 */
export function daysAgo(
  date: string,
  now: Date,
  locale: string,
  style: 'long' | 'narrow' = 'long',
): string {
  const days = daysSince(date, now);
  if (days < 2) {
    // "today" and "yesterday"; longer spans stay numeric, as "last yr." reads oddly in a list.
    return new Intl.RelativeTimeFormat(locale, { numeric: 'auto', style }).format(-days, 'day');
  }
  const format = new Intl.RelativeTimeFormat(locale, { style });
  if (days < 14) {
    return format.format(-days, 'day');
  }
  if (days < 60) {
    return format.format(-Math.floor(days / 7), 'week');
  }
  if (days < 365) {
    return format.format(-Math.floor(days / 30), 'month');
  }
  return format.format(-Math.floor(days / 365), 'year');
}

/** `{{ date | daysAgo: now }}` or `{{ date | daysAgo: now : 'narrow' }}`, in the app's locale. */
@Pipe({ name: 'daysAgo' })
export class DaysAgoPipe implements PipeTransform {
  private readonly locale = inject(LOCALE_ID);

  transform(date: string, now: Date, style: 'long' | 'narrow' = 'long'): string {
    return daysAgo(date, now, this.locale, style);
  }
}
