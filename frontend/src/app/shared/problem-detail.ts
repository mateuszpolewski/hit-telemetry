import { HttpErrorResponse } from '@angular/common/http';

/** RFC 9457 problem details, as returned by every backend API error. */
export interface ProblemDetail {
  type?: string;
  title?: string;
  status?: number;
  detail?: string;
  instance?: string;
}

/** Turns any HTTP or runtime error into a single human-readable sentence. */
export function errorMessage(error: unknown): string {
  if (error instanceof HttpErrorResponse) {
    const problem: unknown = error.error;
    if (isProblemDetail(problem)) {
      return problem.detail ?? problem.title ?? fallback(error);
    }
    return fallback(error);
  }
  return error instanceof Error ? error.message : 'Something went wrong.';
}

/**
 * True when the request named something that does not exist for this user (404), or could not exist at
 * all (400, e.g. a malformed id in a pasted link). Retrying cannot help; the screen should say so.
 */
export function isMissing(error: unknown): boolean {
  return error instanceof HttpErrorResponse && (error.status === 404 || error.status === 400);
}

function isProblemDetail(value: unknown): value is ProblemDetail {
  return typeof value === 'object' && value !== null && ('detail' in value || 'title' in value);
}

function fallback(error: HttpErrorResponse): string {
  if (error.status === 0) {
    return 'Cannot reach the server. Check your connection and try again.';
  }
  return `Request failed with status ${error.status}.`;
}
