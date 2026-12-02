package dev.polewski.hittelemetry.analytics;

import java.util.List;
import java.util.UUID;

/** Public entry point of the analytics module for bulk, idempotent set ingestion. */
public interface WorkoutSetImporter {

    /**
     * Stores the sets for {@code userId}, creating exercises and sessions on demand. Sets whose row
     * hash already exists for the user are counted as duplicates and left untouched. Joins the
     * caller's transaction.
     */
    ImportSummary importSets(UUID userId, UUID importJobId, List<NewWorkoutSet> sets);
}
