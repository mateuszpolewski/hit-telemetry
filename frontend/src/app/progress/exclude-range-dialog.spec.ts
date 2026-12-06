import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ExcludeRangeDialog, RangeApplied } from './exclude-range-dialog';
import { ExerciseProgression, SessionPoint } from './progression.models';
import { exercisePerformedUrl } from './session.models';

function session(date: string, performed = true): SessionPoint {
  return {
    sessionId: `s-${date}`,
    date,
    weightKg: 140,
    reps: 8,
    tutSeconds: null,
    e1rmKg: performed ? 177.33 : null,
    personalRecord: false,
    performed,
  };
}

const LEG_PRESS: ExerciseProgression = {
  id: 'leg',
  name: 'Leg Press',
  bestE1rmKg: 177.33,
  trend: { status: 'PLATEAU', sessionsSinceRecord: 3, lastRecordDate: '2026-03-03' },
  sessions: [
    session('2026-03-03'),
    session('2026-03-10'),
    session('2026-03-17', false),
    session('2026-03-24'),
    session('2026-04-07'),
  ],
};

describe('ExcludeRangeDialog', () => {
  let fixture: ComponentFixture<ExcludeRangeDialog>;
  let http: HttpTestingController;
  let element: HTMLElement;
  let events: (string | RangeApplied)[];

  beforeAll(() => {
    HTMLDialogElement.prototype.showModal ??= function (this: HTMLDialogElement) {
      this.setAttribute('open', '');
    };
    HTMLDialogElement.prototype.close ??= function (this: HTMLDialogElement) {
      this.removeAttribute('open');
    };
  });

  beforeEach(async () => {
    TestBed.configureTestingModule({
      imports: [ExcludeRangeDialog],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(ExcludeRangeDialog);
    element = fixture.nativeElement as HTMLElement;
    events = [];
    fixture.componentInstance.closed.subscribe(() => events.push('closed'));
    fixture.componentInstance.applied.subscribe((applied) => events.push(applied));
    fixture.componentRef.setInput('exercise', LEG_PRESS);
    await fixture.whenStable();
  });

  afterEach(() => http.verify());

  function dateInputs(): HTMLInputElement[] {
    return [...element.querySelectorAll<HTMLInputElement>('input[type=date]')];
  }

  function applyButton(): HTMLButtonElement {
    return element.querySelector<HTMLButtonElement>('button[type=submit]')!;
  }

  async function pick(from: string, to: string): Promise<void> {
    for (const [input, value] of [
      [dateInputs()[0], from],
      [dateInputs()[1], to],
    ] as const) {
      input.value = value;
      input.dispatchEvent(new Event('input'));
      input.dispatchEvent(new Event('blur'));
    }
    await fixture.whenStable();
  }

  it('opens as a modal and waits for both dates', () => {
    expect(element.querySelector('dialog')!.open).toBe(true);
    expect(element.querySelector('.preview')!.textContent).toContain('Pick both dates');
    expect(applyButton().disabled).toBe(true);
  });

  it('previews the sessions in range and counts only those that would change', async () => {
    await pick('2026-03-10', '2026-03-24');

    expect(element.querySelectorAll('.sessions li')).toHaveLength(3);
    expect(element.querySelector('.summary')!.textContent).toMatch(/3 sessions in range\s*·\s*2 will\s*be excluded/);
    expect(element.querySelectorAll('.sessions li.excluded')).toHaveLength(1);
    expect(applyButton().textContent!.trim()).toBe('Exclude 2 sessions');
  });

  it('sends the range and reports the result', async () => {
    await pick('2026-03-10', '2026-03-24');
    applyButton().click();
    await fixture.whenStable();

    const request = http.expectOne(exercisePerformedUrl('leg'));
    expect(request.request.method).toBe('PUT');
    expect(request.request.body).toEqual({ from: '2026-03-10', to: '2026-03-24', performed: false });
    request.flush({ updatedSets: 4, updatedSessions: 2 });

    await vi.waitFor(() =>
      expect(events).toEqual([{ mode: 'exclude', result: { updatedSets: 4, updatedSessions: 2 } }, 'closed']),
    );
  });

  it('restores excluded sessions when switching the action', async () => {
    await pick('2026-03-03', '2026-04-07');
    element.querySelector<HTMLInputElement>('input[value=include]')!.click();
    await fixture.whenStable();

    expect(applyButton().textContent!.trim()).toBe('Restore 1 session');
    applyButton().click();
    await fixture.whenStable();

    const request = http.expectOne(exercisePerformedUrl('leg'));
    expect(request.request.body).toEqual({ from: '2026-03-03', to: '2026-04-07', performed: true });
    request.flush({ updatedSets: 1, updatedSessions: 1 });
    await vi.waitFor(() => expect(events).toContain('closed'));
  });

  function radio(mode: 'exclude' | 'include'): HTMLInputElement {
    return element.querySelector<HTMLInputElement>(`input[value=${mode}]`)!;
  }

  it('offers both actions with their counts for a mixed range', async () => {
    await pick('2026-03-10', '2026-03-24');

    expect(radio('exclude').disabled).toBe(false);
    expect(radio('include').disabled).toBe(false);
    expect(radio('exclude').checked).toBe(true);
    const labels = [...element.querySelectorAll('.mode label')].map((l) => l.textContent!.replace(/\s+/g, ' ').trim());
    expect(labels).toEqual(['Mark as not performed (2)', 'Count as performed again (1)']);
  });

  it('disables counting again when nothing in range is excluded', async () => {
    await pick('2026-03-03', '2026-03-10');

    expect(radio('include').disabled).toBe(true);
    expect(element.querySelector('.mode')!.textContent).toContain('nothing excluded in this range');
    expect(radio('exclude').checked).toBe(true);
  });

  it('switches to counting again when the whole range is already excluded', async () => {
    await pick('2026-03-17', '2026-03-17');

    expect(radio('exclude').disabled).toBe(true);
    expect(radio('include').checked).toBe(true);
    expect(element.querySelector('.mode')!.textContent).toContain('all already excluded');
    expect(applyButton().textContent!.trim()).toBe('Restore 1 session');

    await pick('2026-03-03', '2026-03-10');
    expect(radio('exclude').checked).toBe(true);
  });

  it('starts from a given range, e.g. a copy-paste suggestion', async () => {
    fixture.componentRef.setInput('exercise', null);
    await fixture.whenStable();
    fixture.componentRef.setInput('initialRange', { from: '2026-03-10', to: '2026-03-24' });
    fixture.componentRef.setInput('exercise', LEG_PRESS);
    await fixture.whenStable();

    expect(dateInputs().map((input) => input.value)).toEqual(['2026-03-10', '2026-03-24']);
    expect(applyButton().textContent!.trim()).toBe('Exclude 2 sessions');
  });

  it('keeps its content while it fades out, and starts fresh when opened again', async () => {
    await pick('2026-03-10', '2026-03-24');

    fixture.componentRef.setInput('exercise', null);
    await fixture.whenStable();
    expect(element.querySelector('dialog')!.open).toBe(false);
    expect(element.querySelectorAll('.sessions li')).toHaveLength(3);

    fixture.componentRef.setInput('exercise', LEG_PRESS);
    await fixture.whenStable();
    expect(dateInputs().map((input) => input.value)).toEqual(['', '']);
  });

  it('rejects a range that ends before it starts', async () => {
    await pick('2026-03-24', '2026-03-10');

    expect(element.querySelector('.field-error')!.textContent).toContain('cannot be before');
    expect(applyButton().disabled).toBe(true);
  });

  it('cannot apply when the range has no sessions', async () => {
    await pick('2026-03-11', '2026-03-16');

    expect(element.querySelector('.preview')!.textContent).toContain('No sessions of this exercise in that range');
    expect(radio('exclude').disabled).toBe(false);
    expect(radio('include').disabled).toBe(false);
    expect(applyButton().disabled).toBe(true);
  });

  it('shows the server error and stays open', async () => {
    await pick('2026-03-03', '2026-03-03');
    applyButton().click();
    await fixture.whenStable();

    http
      .expectOne(exercisePerformedUrl('leg'))
      .flush({ title: 'Not Found', detail: 'Exercise not found' }, { status: 404, statusText: 'Not Found' });

    await vi.waitFor(() => expect(element.querySelector('.alert')?.textContent).toContain('Could not apply'));
    expect(events).toEqual([]);
  });
});
