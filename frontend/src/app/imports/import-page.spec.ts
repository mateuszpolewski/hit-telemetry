import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ImportJob } from './import.models';
import { ImportPage, POLL_INTERVAL_MS } from './import-page';
import { IMPORTS_URL } from './imports-api';
import { createImportResponse, csvFile, importJob } from './testing';

describe('ImportPage', () => {
  let fixture: ComponentFixture<ImportPage>;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [ImportPage],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    vi.useRealTimers();
    http.verify();
  });

  async function render(jobs: ImportJob[]): Promise<HTMLElement> {
    fixture = TestBed.createComponent(ImportPage);
    TestBed.tick();
    await respondWithJobs(jobs);
    return fixture.nativeElement as HTMLElement;
  }

  async function respondWithJobs(jobs: ImportJob[]): Promise<void> {
    TestBed.tick();
    http.expectOne({ method: 'GET', url: IMPORTS_URL }).flush(jobs);
    // Not whenStable(): it never settles while timers are faked. The response lands in a microtask.
    await Promise.resolve();
    TestBed.tick();
  }

  function drop(element: HTMLElement, file: File): void {
    const event = new Event('drop', { cancelable: true });
    Object.defineProperty(event, 'dataTransfer', { value: { files: { item: () => file } } });
    element.querySelector('.dropzone')!.dispatchEvent(event);
  }

  it('shows an empty state when there are no imports', async () => {
    const element = await render([]);
    expect(element.textContent).toContain('No imports yet');
  });

  it('lists jobs with their outcome', async () => {
    const element = await render([
      importJob({ id: 'a', status: 'COMPLETED', totalRows: 9, insertedRows: 7, duplicateRows: 2 }),
      importJob({ id: 'b', originalFilename: 'broken.csv', status: 'FAILED', errorMessage: 'Missing column: reps' }),
    ]);

    const rows = element.querySelectorAll('tbody tr');
    expect(rows.length).toBe(2);
    expect(rows[0].textContent).toContain('Completed');
    expect(rows[0].textContent).toContain('7 new · 2 duplicate · 9 total');
    expect(rows[1].textContent).toContain('Failed');
    expect(rows[1].textContent).toContain('Missing column: reps');
  });

  it('shows the API problem detail when the list cannot be loaded', async () => {
    fixture = TestBed.createComponent(ImportPage);
    TestBed.tick();
    http
      .expectOne(IMPORTS_URL)
      .flush({ title: 'Unauthorized', detail: 'Full authentication is required' }, { status: 401, statusText: '' });
    await fixture.whenStable();

    const alert = (fixture.nativeElement as HTMLElement).querySelector('[role=alert]');
    expect(alert?.textContent).toContain('Full authentication is required');
  });

  it('keeps refreshing while a job is still processing', async () => {
    vi.useFakeTimers();
    await render([importJob({ status: 'PROCESSING' })]);

    await vi.advanceTimersByTimeAsync(POLL_INTERVAL_MS);
    await respondWithJobs([importJob({ status: 'COMPLETED', totalRows: 1, insertedRows: 1, duplicateRows: 0 })]);

    await vi.advanceTimersByTimeAsync(POLL_INTERVAL_MS * 3);
    http.expectNone(IMPORTS_URL);
  });

  it('stops refreshing a pending job whose upload window has passed', async () => {
    vi.useFakeTimers();
    const createdAt = new Date(Date.now() - 11 * 60_000).toISOString();
    await render([importJob({ status: 'PENDING', createdAt })]);

    await vi.advanceTimersByTimeAsync(POLL_INTERVAL_MS * 3);
    http.expectNone(IMPORTS_URL);
  });

  it('uploads a dropped CSV straight to S3 and refreshes the list', async () => {
    const element = await render([]);
    const file = csvFile();

    drop(element, file);
    const target = createImportResponse();
    http.expectOne({ method: 'POST', url: IMPORTS_URL }).flush(target);
    await fixture.whenStable();
    expect(element.textContent).toContain('Uploading history.csv');

    http.expectOne({ method: 'PUT', url: target.uploadUrl }).flush('');
    await respondWithJobs([target.job]);

    expect(element.querySelector('.dropzone')?.textContent).toContain('Drop a CSV file here');
    expect(element.querySelector('tbody')?.textContent).toContain('Waiting for upload');
  });

  it('rejects files that are not CSV without calling the API', async () => {
    const element = await render([]);

    drop(element, new File(['{}'], 'export.json'));
    await fixture.whenStable();

    expect(element.querySelector('[role=alert]')?.textContent).toContain('"export.json" is not a .csv file.');
  });

  it('reports a rejected S3 upload', async () => {
    const element = await render([]);

    drop(element, csvFile());
    const target = createImportResponse();
    http.expectOne({ method: 'POST', url: IMPORTS_URL }).flush(target);
    http
      .expectOne({ method: 'PUT', url: target.uploadUrl })
      .flush('<Error><Code>AccessDenied</Code></Error>', { status: 403, statusText: 'Forbidden' });
    await respondWithJobs([target.job]);

    expect(element.querySelector('[role=alert]')?.textContent).toContain('Upload failed: Request failed with status 403.');
  });
});
