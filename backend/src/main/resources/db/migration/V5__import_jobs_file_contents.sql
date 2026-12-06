-- What a completed import held: the app it was exported from (detected from the CSV header, not the
-- file name) and the span of workouts in it. NULL for jobs completed before this migration.
ALTER TABLE import_jobs
    ADD COLUMN source_format      VARCHAR(20),
    ADD COLUMN first_session_date DATE,
    ADD COLUMN last_session_date  DATE,
    ADD CONSTRAINT ck_import_jobs_source_format
        CHECK (source_format IN ('FITNOTES', 'STRONG', 'HEVY', 'HIT_TELEMETRY', 'GENERIC')),
    ADD CONSTRAINT ck_import_jobs_session_span CHECK (first_session_date <= last_session_date);
