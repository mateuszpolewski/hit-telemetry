import { HttpErrorResponse } from '@angular/common/http';
import { errorMessage, isMissing } from './problem-detail';

describe('errorMessage', () => {
  it('prefers the problem detail', () => {
    const error = new HttpErrorResponse({
      status: 400,
      error: { title: 'Bad Request', detail: 'filename: must be a .csv file name' },
    });
    expect(errorMessage(error)).toBe('filename: must be a .csv file name');
  });

  it('falls back to the problem title', () => {
    const error = new HttpErrorResponse({ status: 404, error: { title: 'Not Found' } });
    expect(errorMessage(error)).toBe('Not Found');
  });

  it('explains network failures', () => {
    expect(errorMessage(new HttpErrorResponse({ status: 0 }))).toContain('Cannot reach the server');
  });

  it('reports the status for non-problem bodies such as S3 XML errors', () => {
    const error = new HttpErrorResponse({ status: 403, error: '<Error><Code>SignatureDoesNotMatch</Code></Error>' });
    expect(errorMessage(error)).toBe('Request failed with status 403.');
  });

  it('uses the message of plain errors', () => {
    expect(errorMessage(new Error('boom'))).toBe('boom');
  });
});

describe('isMissing', () => {
  it('is true for a resource that does not exist or an id that cannot', () => {
    expect(isMissing(new HttpErrorResponse({ status: 404 }))).toBe(true);
    expect(isMissing(new HttpErrorResponse({ status: 400 }))).toBe(true);
  });

  it('is false for failures worth retrying', () => {
    expect(isMissing(new HttpErrorResponse({ status: 500 }))).toBe(false);
    expect(isMissing(new HttpErrorResponse({ status: 0 }))).toBe(false);
    expect(isMissing(new Error('boom'))).toBe(false);
  });
});
