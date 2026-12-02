import { HttpErrorResponse } from '@angular/common/http';
import { errorMessage } from './problem-detail';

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
