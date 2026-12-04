-- Sets the athlete logged but did not actually do (e.g. a workout copied forward in the tracking app).
-- They stay visible and editable but are excluded from records, plateaus and activity.
ALTER TABLE workout_sets ADD COLUMN performed BOOLEAN NOT NULL DEFAULT TRUE;
