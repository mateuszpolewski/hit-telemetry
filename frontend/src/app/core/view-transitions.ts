import { DOCUMENT } from '@angular/common';
import { inject } from '@angular/core';
import { ActivatedRouteSnapshot, ViewTransitionInfo } from '@angular/router';

/** Root class while a navigation stays on the same screen (motion.scss). */
export const IN_PAGE_TRANSITION_CLASS = 'in-page-transition';

/**
 * Called for each router view transition. Moving to another screen cross-fades the page. Staying on the
 * same screen with another parameter (another exercise, another year) does not: the content there animates
 * by itself once its data has loaded, and a cross-fade on top would blend the old chart with the new one.
 * Only the selection indicators slide in that case.
 */
export function onViewTransitionCreated({ transition, from, to }: ViewTransitionInfo): void {
  if (leaf(from).component === null || leaf(from).component !== leaf(to).component) {
    return;
  }
  const root = inject(DOCUMENT).documentElement;
  root.classList.add(IN_PAGE_TRANSITION_CLASS);
  void transition.finished.finally(() => root.classList.remove(IN_PAGE_TRANSITION_CLASS));
}

function leaf(route: ActivatedRouteSnapshot): ActivatedRouteSnapshot {
  let current = route;
  while (current.firstChild) {
    current = current.firstChild;
  }
  return current;
}
