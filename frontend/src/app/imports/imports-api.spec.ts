import { HttpEventType, provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { IMPORTS_URL, ImportsApi } from './imports-api';
import { createImportResponse, csvFile } from './testing';

describe('ImportsApi', () => {
  let api: ImportsApi;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    api = TestBed.inject(ImportsApi);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('registers the job, then PUTs the file to the pre-signed URL with the signed headers', () => {
    const file = csvFile();
    const target = createImportResponse();
    const progress: number[] = [];
    let completed = false;

    api.uploadCsv(file).subscribe({ next: (p) => progress.push(p), complete: () => (completed = true) });

    const create = http.expectOne({ method: 'POST', url: IMPORTS_URL });
    expect(create.request.body).toEqual({ filename: 'history.csv' });
    create.flush(target);

    const put = http.expectOne({ method: 'PUT', url: target.uploadUrl });
    expect(put.request.body).toBe(file);
    expect(put.request.headers.get('Content-Type')).toBe('text/csv');
    put.event({ type: HttpEventType.UploadProgress, loaded: 50, total: 100 });
    put.flush('');

    expect(progress).toEqual([0, 0.5, 1]);
    expect(completed).toBe(true);
  });

  it('does not upload when the job cannot be created', () => {
    let failed = false;
    api.uploadCsv(csvFile()).subscribe({ error: () => (failed = true) });

    http.expectOne(IMPORTS_URL).flush({ detail: 'invalid' }, { status: 400, statusText: 'Bad Request' });

    expect(failed).toBe(true);
  });
});
