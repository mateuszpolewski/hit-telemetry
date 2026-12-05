import { restScale, weekColumns, YearAxis } from './rhythm-layout';

describe('YearAxis', () => {
  const axis = new YearAxis(2026);

  it('maps January 1 to 0 and the next January 1 to 100', () => {
    expect(axis.x('2026-01-01')).toBe(0);
    expect(axis.x('2027-01-01')).toBe(100);
    expect(axis.x('2026-07-02')).toBeCloseTo((182 / 365) * 100);
  });

  it('clips dates outside the year', () => {
    expect(axis.x('2025-12-29')).toBe(0);
    expect(axis.x('2027-03-01')).toBe(100);
  });
});

describe('weekColumns', () => {
  const axis = new YearAxis(2026);

  it('clips a week that starts in the previous year and stacks records first', () => {
    const { columns, blockHeight } = weekColumns(axis, [
      { start: '2025-12-29', workouts: 2, recordWorkouts: 1 },
      { start: '2026-01-05', workouts: 0, recordWorkouts: 0 },
    ]);

    expect(columns[0].x).toBe(0);
    expect(columns[0].width).toBeCloseTo((4 / 365) * 100);
    expect(columns[0].blocks).toEqual([{ record: true }, { record: false }]);
    expect(columns[1].off).toBe(true);
    expect(blockHeight).toBe(16);
  });

  it('shrinks blocks when a week has more than two workouts', () => {
    const { blockHeight } = weekColumns(axis, [
      { start: '2026-01-05', workouts: 3, recordWorkouts: 0 },
    ]);

    expect(blockHeight).toBe(10);
  });
});

describe('restScale', () => {
  it('spans three weeks unless a break is longer', () => {
    expect(restScale([{ date: '2026-01-08', days: 7 }]).ticks).toEqual([0, 7, 14, 21]);
    expect(restScale([{ date: '2026-03-08', days: 40 }]).ticks).toEqual([0, 7, 14, 21, 28]);
  });

  it('clips a long break at the top', () => {
    const scale = restScale([{ date: '2026-03-08', days: 40 }]);

    expect(scale.y(40)).toBe(0);
    expect(scale.y(7)).toBe(75);
  });
});
