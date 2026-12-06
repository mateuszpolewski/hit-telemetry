import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { ExerciseGroup, ExercisePicker } from './exercise-picker';
import { ExerciseSummary, TrendStatus } from './progression.models';

function exercise(id: string, name: string, status: TrendStatus): ExerciseSummary {
  return {
    id,
    name,
    sessionCount: 10,
    firstSessionDate: '2026-01-03',
    lastSessionDate: '2026-12-05',
    latestE1rmKg: 100,
    bestE1rmKg: 100,
    trend: { status, sessionsSinceRecord: 0, lastRecordDate: null },
  };
}

const GROUPS: ExerciseGroup[] = [
  {
    heading: 'Exercises',
    exercises: [
      exercise('rack', 'Rack Pull', 'PLATEAU'),
      exercise('crunch', 'Crunch', 'PROGRESSING'),
    ],
  },
  { heading: 'Not trained recently', exercises: [exercise('leg', 'Leg Press', 'INACTIVE')] },
];

describe('ExercisePicker', () => {
  async function render(): Promise<HTMLSelectElement> {
    TestBed.configureTestingModule({ providers: [provideRouter([])] });
    const fixture = TestBed.createComponent(ExercisePicker);
    fixture.componentRef.setInput('groups', GROUPS);
    fixture.componentRef.setInput('selectedId', 'rack');
    fixture.componentRef.setInput('copies', new Map([['rack', 14]]));
    await fixture.whenStable();
    return (fixture.nativeElement as HTMLElement).querySelector('select')!;
  }

  it('lists the exercises by group with their status and copies, the current one selected', async () => {
    const select = await render();

    expect([...select.querySelectorAll('optgroup')].map((g) => g.label)).toEqual([
      'Exercises',
      'Not trained recently',
    ]);
    expect([...select.options].map((o) => o.text.trim())).toEqual([
      'Rack Pull · Plateau · 14 possible copies',
      'Crunch · Progressing',
      'Leg Press · Inactive',
    ]);
    expect(select.value).toBe('rack');
  });

  it('opens the chosen exercise', async () => {
    const select = await render();
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);

    select.value = 'leg';
    select.dispatchEvent(new Event('change'));

    expect(navigate).toHaveBeenCalledWith(['/progress', 'leg']);
  });
});
