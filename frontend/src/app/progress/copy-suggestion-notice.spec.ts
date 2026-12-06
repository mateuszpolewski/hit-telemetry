import { ComponentFixture, TestBed } from '@angular/core/testing';
import { CopySuggestionNotice } from './copy-suggestion-notice';
import { CopySuggestion } from './copy-suggestions';

const RUN: CopySuggestion = {
  exerciseId: 'leg',
  exerciseName: 'Leg Press',
  originalDate: '2026-05-09',
  from: '2026-05-17',
  to: '2026-11-27',
  sessionCount: 24,
  sets: [{ weightKg: 80, reps: 7 }],
};

describe('CopySuggestionNotice', () => {
  let fixture: ComponentFixture<CopySuggestionNotice>;
  let element: HTMLElement;
  let events: string[];

  beforeEach(async () => {
    fixture = TestBed.createComponent(CopySuggestionNotice);
    element = fixture.nativeElement as HTMLElement;
    events = [];
    fixture.componentInstance.review.subscribe(() => events.push('review'));
    fixture.componentInstance.dismiss.subscribe(() => events.push('dismiss'));
    fixture.componentRef.setInput('suggestion', RUN);
    await fixture.whenStable();
  });

  function buttons(): HTMLButtonElement[] {
    return [...element.querySelectorAll('button')];
  }

  it('describes the run and the workout it repeats', () => {
    const text = element.textContent!.replace(/\s+/g, ' ');
    expect(text).toContain('24 sessions from May 17, 2026 to Nov 27, 2026 repeat the May 9, 2026 workout exactly (80 kg × 7)');
  });

  it('emits review and dismiss', () => {
    buttons()[0].click();
    buttons()[1].click();
    expect(events).toEqual(['review', 'dismiss']);
  });

  it('blocks dismissing while a dismissal is saving', async () => {
    fixture.componentRef.setInput('busy', true);
    fixture.componentRef.setInput('saving', true);
    await fixture.whenStable();

    expect(buttons()[1].disabled).toBe(true);
    expect(buttons()[1].textContent!.trim()).toBe('Saving…');
  });
});
