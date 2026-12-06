import { CreateImportResponse, ImportJob } from './import.models';

export function importJob(overrides: Partial<ImportJob> = {}): ImportJob {
  return {
    id: 'job-1',
    originalFilename: 'history.csv',
    status: 'PENDING',
    totalRows: null,
    insertedRows: null,
    duplicateRows: null,
    sourceFormat: null,
    firstSessionDate: null,
    lastSessionDate: null,
    errorMessage: null,
    createdAt: new Date().toISOString(),
    completedAt: null,
    ...overrides,
  };
}

export function createImportResponse(job: ImportJob = importJob()): CreateImportResponse {
  return {
    job,
    uploadUrl: 'http://s3.test/hit-telemetry-imports/imports/user/job-1.csv?X-Amz-Signature=abc',
    method: 'PUT',
    uploadHeaders: { 'Content-Type': 'text/csv' },
    expiresAt: new Date(Date.now() + 600_000).toISOString(),
  };
}

export function csvFile(name = 'history.csv'): File {
  return new File(['date,exercise,weight_kg,reps\n2026-03-03,Leg Press,135,8\n'], name, { type: 'text/csv' });
}
