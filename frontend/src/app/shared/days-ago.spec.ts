import { daysAgo, daysSince } from './days-ago';

describe('daysSince', () => {
  it('counts calendar days to the local day of now, whatever the time of day', () => {
    expect(daysSince('2026-12-05', new Date(2026, 11, 9, 0, 30))).toBe(4);
    expect(daysSince('2026-12-05', new Date(2026, 11, 9, 23, 59))).toBe(4);
    expect(daysSince('2026-12-09', new Date(2026, 11, 9, 8))).toBe(0);
  });

  it('crosses month and year boundaries', () => {
    expect(daysSince('2025-12-28', new Date(2026, 0, 3))).toBe(6);
  });

  it('treats a date after today as today', () => {
    expect(daysSince('2026-12-10', new Date(2026, 11, 9))).toBe(0);
  });
});

describe('daysAgo', () => {
  const now = new Date(2026, 11, 9, 12);
  const ago = (date: string, style?: 'long' | 'narrow') => daysAgo(date, now, 'en-US', style);

  it('names the last two days', () => {
    expect(ago('2026-12-09')).toBe('today');
    expect(ago('2026-12-08')).toBe('yesterday');
  });

  it('counts days for two weeks, then weeks, months and years', () => {
    expect(ago('2026-11-26')).toBe('13 days ago');
    expect(ago('2026-11-25')).toBe('2 weeks ago');
    expect(ago('2026-10-11')).toBe('8 weeks ago');
    expect(ago('2026-10-10')).toBe('2 months ago');
    expect(ago('2025-12-10')).toBe('12 months ago');
    expect(ago('2025-12-09')).toBe('1 year ago');
    expect(ago('2024-12-09')).toBe('2 years ago');
  });

  it('has a compact form for lists', () => {
    expect(ago('2026-12-05', 'narrow')).toBe('4d ago');
    expect(ago('2026-11-11', 'narrow')).toBe('4w ago');
    expect(ago('2026-12-09', 'narrow')).toBe('today');
    expect(ago('2025-11-01', 'narrow')).toBe('1y ago');
  });
});
