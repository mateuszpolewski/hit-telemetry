import { DatePipe, formatDate, PercentPipe } from '@angular/common';
import { httpResource } from '@angular/common/http';
import { Component, computed, DestroyRef, effect, inject, LOCALE_ID, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { errorMessage } from '../shared/problem-detail';
import { ImportJob, ImportStatus, SOURCE_LABELS } from './import.models';
import { IMPORTS_URL, ImportsApi } from './imports-api';

type UploadState =
  | { kind: 'idle' }
  | { kind: 'uploading'; filename: string; progress: number }
  | { kind: 'failed'; message: string };

export const POLL_INTERVAL_MS = 2000;

/** A PENDING job older than the pre-signed URL lifetime (backend `upload-url-ttl`) can no longer receive its file; the backend fails it shortly after. */
const UPLOAD_WINDOW_MS = 10 * 60_000;

const STATUS_LABELS: Record<ImportStatus, string> = {
  PENDING: 'Waiting for upload',
  PROCESSING: 'Processing',
  COMPLETED: 'Completed',
  FAILED: 'Failed',
};

@Component({
  selector: 'app-import-page',
  imports: [DatePipe, PercentPipe],
  templateUrl: './import-page.html',
  styleUrl: './import-page.scss',
})
export class ImportPage {
  private readonly api = inject(ImportsApi);
  private readonly destroyRef = inject(DestroyRef);
  private readonly locale = inject(LOCALE_ID);

  protected readonly jobs = httpResource<ImportJob[]>(() => IMPORTS_URL);
  protected readonly upload = signal<UploadState>({ kind: 'idle' });
  protected readonly dragActive = signal(false);
  protected readonly busy = computed(() => this.upload().kind === 'uploading');
  protected readonly statusLabels = STATUS_LABELS;

  /** True while any job can still change state, so the list keeps refreshing itself. */
  protected readonly polling = computed(() => {
    if (!this.jobs.hasValue()) {
      return false;
    }
    const now = Date.now();
    return this.jobs
      .value()
      .some(
        (job) =>
          job.status === 'PROCESSING' ||
          (job.status === 'PENDING' && now - Date.parse(job.createdAt) < UPLOAD_WINDOW_MS),
      );
  });

  constructor() {
    effect((onCleanup) => {
      if (this.jobs.isLoading() || !this.polling()) {
        return;
      }
      const timer = setTimeout(() => this.jobs.reload(), POLL_INTERVAL_MS);
      onCleanup(() => clearTimeout(timer));
    });
  }

  protected onFileSelected(input: HTMLInputElement): void {
    const file = input.files?.item(0);
    input.value = '';
    if (file) {
      this.start(file);
    }
  }

  protected onDragOver(event: DragEvent): void {
    event.preventDefault();
    this.dragActive.set(!this.busy());
  }

  protected onDrop(event: DragEvent): void {
    event.preventDefault();
    this.dragActive.set(false);
    const file = event.dataTransfer?.files.item(0);
    if (file && !this.busy()) {
      this.start(file);
    }
  }

  /**
   * What the file held, e.g. "FitNotes · Mar 12, 2025 – Nov 27, 2026", so an import is recognizable
   * whatever the file was called. Null until the backend has read the file.
   */
  protected contents(job: ImportJob): string | null {
    if (!job.sourceFormat) {
      return null;
    }
    const source = SOURCE_LABELS[job.sourceFormat];
    const { firstSessionDate: first, lastSessionDate: last } = job;
    if (!first || !last) {
      return source;
    }
    const day = (date: string, format: string) => formatDate(date, format, this.locale);
    const span =
      first === last
        ? day(first, 'MMM d, y')
        : first.slice(0, 4) === last.slice(0, 4)
          ? `${day(first, 'MMM d')} – ${day(last, 'MMM d, y')}`
          : `${day(first, 'MMM d, y')} – ${day(last, 'MMM d, y')}`;
    return `${source} · ${span}`;
  }

  protected describe(error: unknown): string {
    return errorMessage(error);
  }

  private start(file: File): void {
    if (!/\.csv$/i.test(file.name)) {
      this.upload.set({ kind: 'failed', message: `"${file.name}" is not a .csv file.` });
      return;
    }
    this.upload.set({ kind: 'uploading', filename: file.name, progress: 0 });
    this.api
      .uploadCsv(file)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (progress) => this.upload.set({ kind: 'uploading', filename: file.name, progress }),
        error: (error: unknown) => {
          this.upload.set({ kind: 'failed', message: `Upload failed: ${errorMessage(error)}` });
          this.jobs.reload();
        },
        complete: () => {
          this.upload.set({ kind: 'idle' });
          this.jobs.reload();
        },
      });
  }
}
