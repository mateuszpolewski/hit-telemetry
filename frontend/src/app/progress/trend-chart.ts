import {
  afterNextRender,
  Component,
  computed,
  DestroyRef,
  ElementRef,
  inject,
  input,
  LOCALE_ID,
  model,
  output,
  signal,
  viewChild,
} from '@angular/core';
import { axisLabelIndexes, linearScale, niceTicks, segments } from './chart-scales';

export interface ChartPoint {
  /** ISO calendar date (YYYY-MM-DD). */
  date: string;
  value: number | null;
  marked: boolean;
}

const HEIGHT = 200;
const MARGIN = { top: 16, right: 24, bottom: 28, left: 48 };
/** Generous width of one 12px semibold tabular character, to reserve room for the end label. */
const END_LABEL_CHAR_WIDTH = 7.5;
const END_LABEL_GAP = 10;
const MIN_WIDTH = 200;
const BAR_MAX = 24;
const BAR_GAP = 2;
/** Room for one date label ("Mar 2025") plus breathing space. */
const MIN_LABEL_GAP = 80;
/** How long new data takes to draw in from the left edge to the right. */
const DRAW_MS = 700;


/**
 * Single-series time chart (line or columns) in plain SVG. Hover position is a two-way `activeIndex`
 * so sibling charts share one crosshair; only the chart under the pointer or focus shows its tooltip.
 */
@Component({
  selector: 'app-trend-chart',
  templateUrl: './trend-chart.html',
  styleUrl: './trend-chart.scss',
})
export class TrendChart {
  readonly heading = input.required<string>();
  readonly unit = input.required<string>();
  readonly kind = input<'line' | 'column'>('line');
  readonly points = input.required<ChartPoint[]>();
  /** Legend label for marked points; marked points are only emphasised when this is set. */
  readonly markerLabel = input<string | null>(null);
  readonly activeIndex = model<number | null>(null);
  /** A session was chosen: click, or Enter / Space on the focused chart. */
  readonly pick = output<number>();

  // Same locale as Angular's pipes elsewhere on the page. Dates are calendar days, so format them in UTC.
  private readonly locale = inject(LOCALE_ID);
  private readonly valueFormat = new Intl.NumberFormat(this.locale, { maximumFractionDigits: 1 });
  private readonly tickDateFormat = new Intl.DateTimeFormat(this.locale, {
    month: 'short',
    day: 'numeric',
    timeZone: 'UTC',
  });
  /** Used when the series spans more than one calendar year, where a day without a year is ambiguous. */
  private readonly tickMonthFormat = new Intl.DateTimeFormat(this.locale, {
    month: 'short',
    year: 'numeric',
    timeZone: 'UTC',
  });
  private readonly fullDateFormat = new Intl.DateTimeFormat(this.locale, { dateStyle: 'medium', timeZone: 'UTC' });

  private readonly frame = viewChild.required<ElementRef<HTMLElement>>('frame');

  protected readonly height = HEIGHT;
  protected readonly width = signal(640);
  protected readonly engaged = signal(false);

  protected readonly geometry = computed(() => {
    const points = this.points();
    const width = this.width();
    const column = this.kind() === 'column';
    const endLabel = this.endLabel();
    const right = endLabel ? Math.max(MARGIN.right, END_LABEL_GAP + endLabel.length * END_LABEL_CHAR_WIDTH) : MARGIN.right;
    const plot = { left: MARGIN.left, right: width - right, top: MARGIN.top, bottom: HEIGHT - MARGIN.bottom };

    const values = points.flatMap((p) => (p.value === null ? [] : [p.value]));
    const ticks = values.length > 0 ? niceTicks(column ? 0 : Math.min(...values), Math.max(...values)) : [];
    const y = linearScale([ticks[0] ?? 0, ticks.at(-1) ?? 1], [plot.bottom, plot.top]);

    const slot = (plot.right - plot.left) / Math.max(points.length, 1);
    const barWidth = column ? Math.max(4, Math.min(BAR_MAX, slot - BAR_GAP)) : 0;
    const inset = barWidth / 2;
    const times = points.map((p) => Date.parse(p.date));
    const x = linearScale([Math.min(...times), Math.max(...times)], [plot.left + inset, plot.right - inset]);
    const xs = times.map(x);

    const multiYear =
      points.length > 0 && points[0].date.slice(0, 4) !== points.at(-1)!.date.slice(0, 4);
    const tickFormat = multiYear ? this.tickMonthFormat : this.tickDateFormat;
    const labels = times.map((time) => tickFormat.format(time));
    return {
      plot,
      xs,
      barWidth,
      yTicks: ticks.map((value) => ({ y: y(value), label: this.valueFormat.format(value) })),
      xTicks: axisLabelIndexes(xs, labels, MIN_LABEL_GAP).map((i) => ({ x: xs[i], label: labels[i] })),
      ys: points.map((p) => (p.value === null ? null : y(p.value))),
    };
  });

  /**
   * One path per run of values, each with the timing that makes the whole trace draw left to right at one
   * speed when new data arrives (gaps are skipped over, not drawn).
   */
  protected readonly linePaths = computed(() => {
    const { xs, ys } = this.geometry();
    const indexed = ys.map((yValue, i) => ({ x: xs[i], y: yValue }));
    return segments(indexed, (p) => p.y !== null).map((run) => ({
      d: run.map((p, i) => `${i === 0 ? 'M' : 'L'}${p.x.toFixed(1)},${p.y!.toFixed(1)}`).join(' '),
      delay: this.drawTime(run[0].x),
      duration: Math.max(this.drawTime(run.at(-1)!.x) - this.drawTime(run[0].x), 60),
    }));
  });

  /** Columns grow from the baseline with a 4px rounded data end and a square foot. */
  protected readonly columns = computed(() => {
    const { xs, ys, barWidth, plot } = this.geometry();
    return ys.flatMap((top, i) => {
      if (top === null) {
        return [];
      }
      const x0 = xs[i] - barWidth / 2;
      const x1 = xs[i] + barWidth / 2;
      const r = Math.min(4, barWidth / 2, plot.bottom - top);
      const d =
        `M${x0},${plot.bottom} V${top + r} Q${x0},${top} ${x0 + r},${top} ` +
        `H${x1 - r} Q${x1},${top} ${x1},${top + r} V${plot.bottom} Z`;
      return [{ index: i, d, delay: this.drawTime(xs[i]) }];
    });
  });

  protected readonly markers = computed(() => {
    if (!this.markerLabel()) {
      return [];
    }
    const { xs, ys } = this.geometry();
    return this.points().flatMap((p, i) =>
      p.marked && ys[i] !== null ? [{ x: xs[i], y: ys[i]!, delay: this.drawTime(xs[i]) }] : [],
    );
  });

  /** When the left-to-right draw-in reaches `x`, in ms. */
  private drawTime(x: number): number {
    const { plot } = this.geometry();
    return Math.round(((x - plot.left) / Math.max(plot.right - plot.left, 1)) * DRAW_MS);
  }

  /** Text of the end label, known before layout so the plot can leave room for it. */
  private readonly endLabel = computed(() => {
    const points = this.points();
    const i = lastIndexWhere(points, (p) => p.value !== null);
    return i < 0 ? null : `${this.valueFormat.format(points[i].value!)} ${this.unit()}`;
  });

  /** The last value is labelled directly; everything else is on the axis, tooltip and table. */
  protected readonly endpoint = computed(() => {
    const label = this.endLabel();
    const { xs, ys, barWidth } = this.geometry();
    const i = lastIndexWhere(ys, (y) => y !== null);
    if (label === null || i < 0) {
      return null;
    }
    const offset = this.kind() === 'column' ? barWidth / 2 + 6 : END_LABEL_GAP;
    return { x: xs[i], labelX: xs[i] + offset, y: ys[i]!, label };
  });

  protected readonly active = computed(() => {
    const index = this.activeIndex();
    const point = index === null ? undefined : this.points()[index];
    if (index === null || point === undefined) {
      return null;
    }
    const { xs, ys } = this.geometry();
    return {
      x: xs[index],
      y: ys[index],
      value: point.value === null ? '—' : `${this.valueFormat.format(point.value)} ${this.unit()}`,
      date: this.fullDateFormat.format(Date.parse(point.date)),
      marked: point.marked && this.markerLabel() !== null,
      flip: xs[index] > this.width() / 2,
    };
  });

  protected readonly summary = computed(() => {
    const points = this.points();
    const end = this.endpoint();
    return `${this.heading()}: ${points.length} sessions` + (end ? `, latest ${end.label}` : '');
  });

  constructor() {
    const destroyRef = inject(DestroyRef);
    afterNextRender(() => {
      // The floor only guards against a collapsed frame; it must stay below the narrowest phone layout.
      const observer = new ResizeObserver(([entry]) =>
        this.width.set(Math.max(MIN_WIDTH, Math.round(entry.contentRect.width))),
      );
      // The frame, not the host: the host's width includes the card padding the SVG sits inside.
      observer.observe(this.frame().nativeElement);
      destroyRef.onDestroy(() => observer.disconnect());
    });
  }

  protected onPointerMove(event: PointerEvent): void {
    const svg = (event.currentTarget as SVGElement).ownerSVGElement ?? (event.currentTarget as SVGSVGElement);
    const left = svg.getBoundingClientRect().left;
    const pointerX = event.clientX - left;
    const xs = this.geometry().xs;
    let nearest = 0;
    xs.forEach((x, i) => {
      if (Math.abs(x - pointerX) < Math.abs(xs[nearest] - pointerX)) {
        nearest = i;
      }
    });
    this.engaged.set(true);
    this.activeIndex.set(xs.length > 0 ? nearest : null);
  }

  protected onClick(): void {
    const index = this.activeIndex();
    if (index !== null) {
      this.pick.emit(index);
    }
  }

  protected onPointerLeave(): void {
    this.engaged.set(false);
    this.activeIndex.set(null);
  }

  protected onFocus(): void {
    this.engaged.set(true);
    if (this.activeIndex() === null && this.points().length > 0) {
      this.activeIndex.set(this.points().length - 1);
    }
  }

  protected onKeydown(event: KeyboardEvent): void {
    const last = this.points().length - 1;
    const current = this.activeIndex() ?? last;
    const next =
      event.key === 'ArrowLeft' ? Math.max(0, current - 1)
      : event.key === 'ArrowRight' ? Math.min(last, current + 1)
      : event.key === 'Home' ? 0
      : event.key === 'End' ? last
      : null;
    if (next !== null) {
      event.preventDefault();
      this.activeIndex.set(next);
    } else if ((event.key === 'Enter' || event.key === ' ') && this.activeIndex() !== null) {
      event.preventDefault();
      this.pick.emit(this.activeIndex()!);
    }
  }
}

function lastIndexWhere<T>(items: T[], test: (item: T) => boolean): number {
  for (let i = items.length - 1; i >= 0; i--) {
    if (test(items[i])) {
      return i;
    }
  }
  return -1;
}
