import { axisLabelIndexes, linearScale, niceTicks, segments } from './chart-scales';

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

  describe('axisLabelIndexes', () => {
    const distinct = (n: number) => Array.from({ length: n }, (_, i) => `d${i}`);

    it('labels every point when there is room and always keeps both ends', () => {
      expect(axisLabelIndexes([0, 100, 200], distinct(3), 80)).toEqual([0, 1, 2]);
      expect(axisLabelIndexes([0, 50, 100, 150, 200, 250], distinct(6), 80)).toEqual([0, 2, 5]);
    });

    it('spaces labels by position when sessions are unevenly spread in time', () => {
      // Five sessions bunched in the first weeks, then two months later.
      const xs = [0, 10, 20, 30, 40, 400, 420, 800];
      expect(axisLabelIndexes(xs, distinct(8), 80)).toEqual([0, 5, 7]);
    });

    it('drops a label that would crowd the last one', () => {
      expect(axisLabelIndexes([0, 100, 170], distinct(3), 80)).toEqual([0, 2]);
      expect(axisLabelIndexes([0, 30], distinct(2), 80)).toEqual([1]);
    });

    it('never repeats a label', () => {
      const labels = ['Dec 2025', 'Dec 2025', 'Jan 2026', 'Jan 2026'];
      expect(axisLabelIndexes([0, 100, 200, 300], labels, 80)).toEqual([0, 3]);
    });

    it('handles empty and single-point series', () => {
      expect(axisLabelIndexes([], [], 80)).toEqual([]);
      expect(axisLabelIndexes([5], ['d0'], 80)).toEqual([0]);
    });
  });
});
