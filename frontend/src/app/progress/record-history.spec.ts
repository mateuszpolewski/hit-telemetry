import { ComponentFixture, TestBed } from '@angular/core/testing';
import { SessionPoint } from './progression.models';
import { RecordHistory, recordHistory } from './record-history';

function session(
  date: string,
  e1rmKg: number | null,
  personalRecord = false,
  performed = true,
): SessionPoint {
  return {
    sessionId: date,
    date,
    weightKg: 80,
    reps: 8,
    tutSeconds: null,
    e1rmKg,
    personalRecord,
    performed,
  };
}

describe('recordHistory', () => {
  it('lists records newest first with the gain and sessions each took', () => {
    const entries = recordHistory([
      session('2026-01-01', 100),
      session('2026-01-08', 102.5, true),
      session('2026-01-15', 101),
      session('2026-01-22', 102.5),
      session('2026-01-29', 105, true),
    ]);

    expect(entries.map((e) => [e.session.date, e.gainKg, e.sessionsTaken])).toEqual([
      ['2026-01-29', 2.5, 3],
      ['2026-01-08', 2.5, 1],
      ['2026-01-01', null, null],
    ]);
  });

  it('skips unrated and not performed sessions, also when counting sessions taken', () => {
    const entries = recordHistory([
      session('2026-01-01', null),
      session('2026-01-08', 100),
      session('2026-01-15', 90, false, false),
      session('2026-01-22', 110, true),
    ]);

    expect(entries.map((e) => [e.session.date, e.gainKg, e.sessionsTaken])).toEqual([
      ['2026-01-22', 10, 1],
      ['2026-01-08', null, null],
    ]);
  });

  it('is empty without a rated session', () => {
    expect(recordHistory([session('2026-01-01', null)])).toEqual([]);
  });
});

describe('RecordHistory', () => {
  let fixture: ComponentFixture<RecordHistory>;
  let element: HTMLElement;

  async function render(sessions: SessionPoint[]): Promise<void> {
    fixture.componentRef.setInput('sessions', sessions);
    await fixture.whenStable();
  }

  function rows(): string[] {
    return [...element.querySelectorAll<HTMLTableRowElement>('tbody tr')].map((row) =>
      [...row.cells].map((cell) => cell.textContent!.replace(/\s+/g, ' ').trim()).join(' | '),
    );
  }

  beforeEach(() => {
    fixture = TestBed.createComponent(RecordHistory);
    element = fixture.nativeElement as HTMLElement;
  });

  it('shows each record with its set, e1RM, gain and sessions taken', async () => {
    await render([session('2026-01-01', 100), session('2026-01-08', 102.5, true)]);

    expect(element.querySelector('header')!.textContent).toContain('1 personal record');
    expect(rows()).toEqual([
      'Jan 8, 2026 | 80 kg × 8 | 102.5 kg | +2.5 kg1 session | 1 session',
      'Jan 1, 2026 | 80 kg × 8 | 100 kg | Baseline | ',
    ]);
  });

  it('opens the session whose date is selected', async () => {
    const opened: string[] = [];
    fixture.componentInstance.open.subscribe((id) => opened.push(id));
    await render([session('2026-01-01', 100), session('2026-01-08', 102.5, true)]);

    element.querySelector<HTMLButtonElement>('tbody button')!.click();

    expect(opened).toEqual(['2026-01-08']);
  });

  it('shows the latest five records until expanded', async () => {
    const sessions = [session('2026-01-01', 100)];
    for (let day = 2; day <= 8; day++) {
      sessions.push(session(`2026-01-0${day}`, 100 + day, true));
    }
    await render(sessions);
    expect(rows()).toHaveLength(5);

    const toggle = element.querySelector<HTMLButtonElement>('.toggle')!;
    expect(toggle.textContent!.trim()).toBe('Show all 8');
    toggle.click();
    await fixture.whenStable();

    expect(rows()).toHaveLength(8);
    expect(toggle.textContent!.trim()).toBe('Show latest only');
  });

  it('says when nothing beat the baseline yet', async () => {
    await render([session('2026-01-01', 100), session('2026-01-08', 95)]);

    expect(element.querySelector('table')).toBeNull();
    expect(element.textContent).toContain('No record beyond the baseline of 100 kg yet.');
  });
});
