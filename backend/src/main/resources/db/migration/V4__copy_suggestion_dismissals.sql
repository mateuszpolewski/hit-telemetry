-- Runs of identical sessions the athlete confirmed as real training ("They're real"), so they are not
-- suggested as copy-paste again. A run is identified by the date of its original session; it is suggested
-- again only if it grows past to_date.
CREATE TABLE copy_suggestion_dismissals (
    user_id       UUID        NOT NULL,
    exercise_id   UUID        NOT NULL,
    original_date DATE        NOT NULL,
    to_date       DATE        NOT NULL,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT pk_copy_suggestion_dismissals PRIMARY KEY (user_id, exercise_id, original_date),
    CONSTRAINT fk_copy_suggestion_dismissals_exercise FOREIGN KEY (exercise_id, user_id)
        REFERENCES exercises (id, user_id) ON DELETE CASCADE,
    CONSTRAINT ck_copy_suggestion_dismissals_range CHECK (to_date >= original_date)
);
