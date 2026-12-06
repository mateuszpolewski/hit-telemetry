import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { SessionDrawer } from './session-drawer';
import { performedUrl, SessionDetail, sessionUrl, setUrl } from './session.models';

const SESSION: SessionDetail = {
  id: 'session-1',
  date: '2026-05-05',
  notes: null,
  sets: [
    {
      id: 'set-chest',
      exerciseId: 'chest',
      exerciseName: 'Chest Press',
      weightKg: 80,
      reps: 7,
      tutSeconds: 70,
      e1rmKg: 98.67,
      reachedFailure: true,
      setOrder: 1,
      notes: null,
      performed: true,
    },
    {
      id: 'set-leg',
      exerciseId: 'leg',
      exerciseName: 'Leg Press',
      weightKg: 150,
      reps: 7,
      tutSeconds: null,
      e1rmKg: 185,
      reachedFailure: false,
      setOrder: 1,
      notes: 'Seat 5',
      performed: true,
    },
  ],
};

describe('SessionDrawer', () => {
  let fixture: ComponentFixture<SessionDrawer>;
  let http: HttpTestingController;
  let element: HTMLElement;
  let events: string[];

  beforeAll(() => {
    // jsdom has no modal dialog support; emulate just the open state.
    HTMLDialogElement.prototype.showModal ??= function (this: HTMLDialogElement) {
      this.setAttribute('open', '');
    };
    HTMLDialogElement.prototype.close ??= function (this: HTMLDialogElement) {
      this.removeAttribute('open');
    };
  });

  beforeEach(async () => {
    TestBed.configureTestingModule({
      imports: [SessionDrawer],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(SessionDrawer);
    element = fixture.nativeElement as HTMLElement;
    events = [];
    fixture.componentInstance.closed.subscribe(() => events.push('closed'));
    fixture.componentInstance.saved.subscribe(() => events.push('saved'));

    fixture.componentRef.setInput('sessionId', SESSION.id);
    TestBed.tick();
    http.expectOne(sessionUrl(SESSION.id)).flush(SESSION);
    await fixture.whenStable();
  });

  afterEach(() => http.verify());

  function tutInput(index: number): HTMLInputElement {
    return element.querySelectorAll<HTMLInputElement>('.set input[type=number]')[index];
  }

  function performedBox(index: number): HTMLInputElement {
    return element.querySelectorAll<HTMLInputElement>('.set input[type=checkbox]')[index];
  }

  async function type(field: HTMLInputElement | HTMLTextAreaElement, value: string): Promise<void> {
    field.value = value;
    field.dispatchEvent(new Event('input'));
    field.dispatchEvent(new Event('blur'));
    await fixture.whenStable();
  }

  function saveButton(): HTMLButtonElement {
    return element.querySelector<HTMLButtonElement>('button[type=submit]')!;
  }

  it('opens as a modal and lists every set of the session', () => {
    expect(element.querySelector('dialog')?.hasAttribute('open')).toBe(true);
    expect(element.querySelector('h2')?.textContent).toContain('Tuesday, May 5, 2026');
    const sets = element.querySelectorAll('.set');
    expect(sets).toHaveLength(2);
    expect(sets[1].textContent).toContain('stopped before failure');
    expect(sets[1].textContent).toContain('Seat 5');
    expect(tutInput(0).value).toBe('70');
    expect(tutInput(1).value).toBe('');
  });

  it('saves only the fields that changed', async () => {
    await type(tutInput(1), '84');
    await type(element.querySelector('textarea')!, '  Felt strong  ');

    saveButton().click();
    await fixture.whenStable();

    const setRequest = http.expectOne(setUrl('set-leg'));
    expect(setRequest.request.method).toBe('PATCH');
    expect(setRequest.request.body).toEqual({ tutSeconds: 84 });
    const notesRequest = http.expectOne(sessionUrl(SESSION.id));
    expect(notesRequest.request.body).toEqual({ notes: 'Felt strong' });
    http.expectNone(setUrl('set-chest'));

    setRequest.flush({});
    notesRequest.flush({});

    await vi.waitFor(() => expect(events).toEqual(['saved', 'closed']));
  });

  it('marks a set not performed with its own request and strikes it through', async () => {
    expect(performedBox(0).checked).toBe(true);
    performedBox(0).click();
    await fixture.whenStable();
    expect(element.querySelectorAll('.set')[0].classList).toContain('not-performed');

    saveButton().click();
    await fixture.whenStable();

    const request = http.expectOne(performedUrl('set-chest'));
    expect(request.request.method).toBe('PUT');
    expect(request.request.body).toEqual({ performed: false });
    http.expectNone(setUrl('set-chest'));
    request.flush({});

    await vi.waitFor(() => expect(events).toEqual(['saved', 'closed']));
  });

  it('blocks saving out-of-range TUT', async () => {
    await type(tutInput(0), '-5');

    expect(element.querySelector('.field-error')?.textContent).toContain('TUT cannot be negative');
    expect(saveButton().disabled).toBe(true);
  });

  it('closes without requests when nothing changed', async () => {
    saveButton().click();
    await fixture.whenStable();

    expect(events).toEqual(['closed']);
  });

  it('asks before discarding edits on Escape', async () => {
    await type(tutInput(0), '75');

    element.querySelector('dialog')!.dispatchEvent(new Event('cancel', { cancelable: true }));
    await fixture.whenStable();

    expect(element.querySelector('.discard')?.textContent).toContain('Discard your unsaved changes?');
    expect(events).toEqual([]);

    (element.querySelector('.discard button') as HTMLButtonElement).click();
    expect(events).toEqual(['closed']);
  });

  it('keeps the drawer open and explains a failed save', async () => {
    await type(tutInput(0), '75');
    saveButton().click();
    await fixture.whenStable();

    http.expectOne(setUrl('set-chest')).flush({ detail: 'Set abc not found' }, { status: 404, statusText: '' });

    await vi.waitFor(async () => {
      await fixture.whenStable();
      expect(element.querySelector('.drawer-footer [role=alert]')?.textContent).toContain(
        'Could not save: Set abc not found',
      );
    });
    expect(events).toEqual([]);
  });

  it('highlights and scrolls to the sets of the exercise it was opened from, once', async () => {
    const scrolled: Element[] = [];
    Element.prototype.scrollIntoView = function (this: Element) {
      scrolled.push(this);
    };
    fixture.componentRef.setInput('focusExerciseId', 'leg');
    await fixture.whenStable();

    const sets = [...element.querySelectorAll('li.set')];
    expect(sets.map((set) => set.classList.contains('focus'))).toEqual([false, true]);
    expect(sets[1].getAttribute('aria-current')).toBe('true');
    expect(scrolled).toEqual([sets[1]]);

    element.querySelector('textarea')!.value = 'Felt strong';
    element.querySelector('textarea')!.dispatchEvent(new Event('input'));
    await fixture.whenStable();
    expect(scrolled).toHaveLength(1);
  });
});
