import { linearScale, niceTicks, segments, spreadIndexes } from './chart-scales';

describe('chart scales', () => {
  it('produces round ticks that cover the data', () => {
    expect(niceTicks(95.58, 177.33)).toEqual([75, 100, 125, 150, 175, 200]);
    expect(niceTicks(0, 97)).toEqual([0, 25, 50, 75, 100]);
  });

  it('widens a single value into a readable range', () => {
    const ticks = niceTicks(96, 96);
    expect(ticks[0]).toBeLessThan(96);
    expect(ticks.at(-1)).toBeGreaterThan(96);
  });

  it('maps values linearly and centres a degenerate domain', () => {
    expect(linearScale([0, 10], [0, 100])(2.5)).toBe(25);
    expect(linearScale([0, 10], [100, 0])(10)).toBe(0);
    expect(linearScale([5, 5], [0, 100])(5)).toBe(50);
  });

  it('breaks a line at missing values', () => {
    expect(segments([1, null, 2, 3, null], (v) => v !== null)).toEqual([[1], [2, 3]]);
  });

  it('spreads axis labels evenly and keeps both ends', () => {
    expect(spreadIndexes(3, 5)).toEqual([0, 1, 2]);
    expect(spreadIndexes(10, 4)).toEqual([0, 3, 6, 9]);
    expect(spreadIndexes(15, 10)).toEqual([0, 2, 4, 6, 8, 10, 12, 14]);
    expect(spreadIndexes(15, 6)).toEqual([0, 3, 6, 9, 12, 14]);
  });
});
