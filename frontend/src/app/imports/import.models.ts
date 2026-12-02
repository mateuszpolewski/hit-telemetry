export type ImportStatus = 'PENDING' | 'PROCESSING' | 'COMPLETED' | 'FAILED';

export interface ImportJob {
  id: string;
  originalFilename: string;
  status: ImportStatus;
  totalRows: number | null;
  insertedRows: number | null;
  duplicateRows: number | null;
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

