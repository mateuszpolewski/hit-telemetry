-- Supports the sweep that expires PENDING jobs whose upload never arrived.
CREATE INDEX ix_import_jobs_pending_created ON import_jobs (created_at) WHERE status = 'PENDING';
