import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ChartPoint, TrendChart } from './trend-chart';

const POINTS: ChartPoint[] = [
  { date: '2026-03-03', value: 95.6, marked: false },
  { date: '2026-03-10', value: 99, marked: true },
  { date: '2026-03-17', value: null, marked: false },
  { date: '2026-03-24', value: 96, marked: false },
];

describe('TrendChart', () => {
  let fixture: ComponentFixture<TrendChart>;
  let element: HTMLElement;

  async function render(inputs: Record<string, unknown>): Promise<void> {
    fixture = TestBed.createComponent(TrendChart);
    fixture.componentRef.setInput('heading', 'Estimated 1RM');
    fixture.componentRef.setInput('unit', 'kg');
    fixture.componentRef.setInput('points', POINTS);
    for (const [name, value] of Object.entries(inputs)) {
      fixture.componentRef.setInput(name, value);
    }
    element = fixture.nativeElement as HTMLElement;
    await fixture.whenStable();
  }

  function press(key: string): void {
    element.querySelector('svg')!.dispatchEvent(new KeyboardEvent('keydown', { key }));
  }

  it('labels the latest value directly and breaks the line at missing values', async () => {
    await render({});

    expect(element.querySelector('.end-label')?.textContent?.trim()).toBe('96 kg');
    expect(element.querySelectorAll('path.line')).toHaveLength(2);
    expect(element.querySelector('svg')?.getAttribute('aria-label')).toContain('4 sessions, latest 96 kg');
  });

  it('draws the trace in from left to right and redraws it only for new data', async () => {
    await render({});

    const delays = () => [...element.querySelectorAll<SVGPathElement>('path.line')].map((p) => parseInt(p.style.animationDelay));
    const first = element.querySelector('path.line')!;
    expect(delays()[0]).toBe(0);
    expect(delays()[1]).toBeGreaterThan(delays()[0]);

    fixture.componentRef.setInput('activeIndex', 1);
    await fixture.whenStable();
    expect(element.querySelector('path.line')).toBe(first);

    fixture.componentRef.setInput('points', [...POINTS]);
    await fixture.whenStable();
    expect(element.querySelector('path.line')).not.toBe(first);
  });

  it('marks flagged points only when they have a legend label', async () => {
    await render({});
    expect(element.querySelectorAll('circle.marker')).toHaveLength(0);

    fixture.componentRef.setInput('markerLabel', 'Personal record');
    await fixture.whenStable();

    expect(element.querySelectorAll('circle.marker')).toHaveLength(1);
    expect(element.querySelector('figcaption')?.textContent).toContain('Personal record');
  });

  it('leaves room for a long end label inside the chart', async () => {
    await render({ points: [...POINTS, { date: '2026-03-31', value: 1234.5, marked: false }] });

    const label = element.querySelector('.end-label')!;
    const width = Number(element.querySelector('svg')!.getAttribute('width'));
    const labelText = label.textContent!.trim();
    expect(labelText).toBe('1,234.5 kg');
    // 7px per character comfortably covers 12px semibold tabular digits.
    expect(Number(label.getAttribute('x')) + labelText.length * 7).toBeLessThanOrEqual(width);
  });

  function xTickLabels(): string[] {
    return [...element.querySelectorAll('text.tick[text-anchor=middle]')].map((t) => t.textContent!.trim());
  }

  it('labels the time axis with days within one year and with months across years', async () => {
    await render({});
    expect(xTickLabels()).toEqual(['Mar 3', 'Mar 10', 'Mar 17', 'Mar 24']);

    fixture.componentRef.setInput('points', [
      { date: '2025-03-12', value: 80, marked: false },
      { date: '2025-09-16', value: 112, marked: false },
      { date: '2026-11-27', value: 99, marked: false },
    ]);
    await fixture.whenStable();
    expect(xTickLabels()).toEqual(['Mar 2025', 'Sep 2025', 'Nov 2026']);
  });

  it('draws columns from the baseline for column charts', async () => {
    await render({ kind: 'column' });

    expect(element.querySelectorAll('path.column')).toHaveLength(3);
    expect(element.querySelector('path.line')).toBeNull();
  });

  it('reads sessions with the keyboard and shares the position', async () => {
    await render({ markerLabel: 'Personal record' });

    element.querySelector('svg')!.dispatchEvent(new FocusEvent('focus'));
    press('ArrowLeft');
    press('ArrowLeft');
    await fixture.whenStable();

    expect(fixture.componentInstance.activeIndex()).toBe(1);
    const tooltip = element.querySelector('.tooltip')!.textContent!;
    expect(tooltip).toContain('99 kg');
    expect(tooltip).toContain('Mar 10, 2026');
    expect(tooltip).toContain('Personal record');

    press('Home');
    await fixture.whenStable();
    expect(fixture.componentInstance.activeIndex()).toBe(0);
  });

  it('opens the active session on Enter', async () => {
    await render({});
    const picked: number[] = [];
    fixture.componentInstance.pick.subscribe((index) => picked.push(index));

    element.querySelector('svg')!.dispatchEvent(new FocusEvent('focus'));
    press('ArrowLeft');
    press('Enter');

    expect(picked).toEqual([2]);
  });
});
