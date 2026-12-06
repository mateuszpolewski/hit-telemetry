export type ImportStatus = 'PENDING' | 'PROCESSING' | 'COMPLETED' | 'FAILED';

/** The app a file was exported from, recognized by the backend from its header (never from the file name). */
export type SourceFormat = 'FITNOTES' | 'STRONG' | 'HEVY' | 'HIT_TELEMETRY' | 'GENERIC';

export const SOURCE_LABELS: Record<SourceFormat, string> = {
  FITNOTES: 'FitNotes',
  STRONG: 'Strong',
  HEVY: 'Hevy',
  HIT_TELEMETRY: 'HIT Telemetry',
  GENERIC: 'CSV',
};

export interface ImportJob {
  id: string;
  originalFilename: string;
  status: ImportStatus;
  totalRows: number | null;
  insertedRows: number | null;
  duplicateRows: number | null;
  /** Set once completed; null for imports completed before the backend recorded it. */
  sourceFormat: SourceFormat | null;
  /** Calendar days (YYYY-MM-DD) of the first and last workout in the file, once completed. */
  firstSessionDate: string | null;
  lastSessionDate: string | null;
  errorMessage: string | null;
  createdAt: string;
  completedAt: string | null;
}

/** Instructions for the direct-to-S3 upload; {@link uploadHeaders} are part of the signature. */
export interface CreateImportResponse {
  job: ImportJob;
  uploadUrl: string;
  method: string;
  uploadHeaders: Record<string, string>;
  expiresAt: string;
}

