import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, ViewTransitionInfo } from '@angular/router';
import { IN_PAGE_TRANSITION_CLASS, onViewTransitionCreated } from './view-transitions';

class ProgressScreen {}
class ReviewScreen {}

/** A root snapshot whose deepest child shows `component`. */
function route(component: unknown): ActivatedRouteSnapshot {
  return { firstChild: { firstChild: null, component } } as unknown as ActivatedRouteSnapshot;
}

describe('onViewTransitionCreated', () => {
  const root = document.documentElement;
  let finish: () => void;

  function navigate(from: unknown, to: unknown): void {
    const transition = { finished: new Promise<void>((resolve) => (finish = resolve)) };
    TestBed.runInInjectionContext(() =>
      onViewTransitionCreated({ transition, from: route(from), to: route(to) } as unknown as ViewTransitionInfo),
    );
  }

  it('cross-fades when moving to another screen', () => {
    navigate(ProgressScreen, ReviewScreen);

    expect(root.classList).not.toContain(IN_PAGE_TRANSITION_CLASS);
  });

  it('only slides the indicators when the same screen shows another exercise or year', async () => {
    navigate(ReviewScreen, ReviewScreen);
    expect(root.classList).toContain(IN_PAGE_TRANSITION_CLASS);

    finish();
    await vi.waitFor(() => expect(root.classList).not.toContain(IN_PAGE_TRANSITION_CLASS));
  });
});
