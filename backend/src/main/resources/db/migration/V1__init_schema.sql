-- HIT Telemetry initial schema.
-- Every user-owned table carries user_id; child tables reference parents via (id, user_id)
-- composite foreign keys so rows can never point at another tenant's data.

CREATE TABLE exercises (
    id              UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id         UUID         NOT NULL,
    normalized_name VARCHAR(120) NOT NULL,
    display_name    VARCHAR(120) NOT NULL,
    muscle_group    VARCHAR(50),
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_exercises_user_normalized_name UNIQUE (user_id, normalized_name),
    CONSTRAINT uq_exercises_id_user UNIQUE (id, user_id),
    CONSTRAINT ck_exercises_normalized_name_not_blank CHECK (btrim(normalized_name) <> '')
);

CREATE TABLE import_jobs (
    id                UUID          PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id           UUID          NOT NULL,
    s3_key            VARCHAR(1024) NOT NULL,
    original_filename VARCHAR(255)  NOT NULL,
    status            VARCHAR(20)   NOT NULL DEFAULT 'PENDING',
    total_rows        INTEGER       NOT NULL DEFAULT 0,
    inserted_rows     INTEGER       NOT NULL DEFAULT 0,
    duplicate_rows    INTEGER       NOT NULL DEFAULT 0,
    error_message     TEXT,
    created_at        TIMESTAMPTZ   NOT NULL DEFAULT now(),
    completed_at      TIMESTAMPTZ,
    CONSTRAINT uq_import_jobs_s3_key UNIQUE (s3_key),
    CONSTRAINT uq_import_jobs_id_user UNIQUE (id, user_id),
    CONSTRAINT ck_import_jobs_status CHECK (status IN ('PENDING', 'PROCESSING', 'COMPLETED', 'FAILED')),
    CONSTRAINT ck_import_jobs_row_counts CHECK (
        total_rows >= 0 AND inserted_rows >= 0 AND duplicate_rows >= 0
        AND inserted_rows + duplicate_rows <= total_rows
    ),
    CONSTRAINT ck_import_jobs_completed_at CHECK (
        (status IN ('COMPLETED', 'FAILED')) = (completed_at IS NOT NULL)
    )
);

CREATE INDEX ix_import_jobs_user_created ON import_jobs (user_id, created_at DESC);

CREATE TABLE workout_sessions (
    id           UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id      UUID        NOT NULL,
    session_date DATE        NOT NULL,
    notes        TEXT,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_workout_sessions_user_date UNIQUE (user_id, session_date),
    CONSTRAINT uq_workout_sessions_id_user UNIQUE (id, user_id)
);

CREATE TABLE workout_sets (
    id              UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id         UUID         NOT NULL,
    session_id      UUID         NOT NULL,
    exercise_id     UUID         NOT NULL,
    import_job_id   UUID,
    row_hash        VARCHAR(64)  NOT NULL,
    weight_kg       NUMERIC(6, 2) NOT NULL,
    reps            INTEGER      NOT NULL,
    tut_seconds     INTEGER,
    e1rm_kg         NUMERIC(6, 2),
    reached_failure BOOLEAN      NOT NULL DEFAULT TRUE,
    set_order       INTEGER      NOT NULL DEFAULT 1,
    notes           TEXT,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_workout_sets_user_row_hash UNIQUE (user_id, row_hash),
    CONSTRAINT fk_workout_sets_session FOREIGN KEY (session_id, user_id)
        REFERENCES workout_sessions (id, user_id) ON DELETE CASCADE,
    CONSTRAINT fk_workout_sets_exercise FOREIGN KEY (exercise_id, user_id)
        REFERENCES exercises (id, user_id) ON DELETE RESTRICT,
    CONSTRAINT fk_workout_sets_import_job FOREIGN KEY (import_job_id, user_id)
        REFERENCES import_jobs (id, user_id) ON DELETE SET NULL (import_job_id),
    CONSTRAINT ck_workout_sets_row_hash_sha256 CHECK (row_hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT ck_workout_sets_weight CHECK (weight_kg >= 0),
    CONSTRAINT ck_workout_sets_reps CHECK (reps >= 0),
    CONSTRAINT ck_workout_sets_tut CHECK (tut_seconds IS NULL OR tut_seconds >= 0),
    CONSTRAINT ck_workout_sets_e1rm CHECK (e1rm_kg IS NULL OR e1rm_kg >= 0),
    CONSTRAINT ck_workout_sets_set_order CHECK (set_order > 0)
);

CREATE INDEX ix_workout_sets_user_exercise ON workout_sets (user_id, exercise_id, session_id);
CREATE INDEX ix_workout_sets_session ON workout_sets (session_id);
CREATE INDEX ix_workout_sets_import_job ON workout_sets (import_job_id) WHERE import_job_id IS NOT NULL;
