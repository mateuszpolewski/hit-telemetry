package dev.polewski.hittelemetry.ingestion.csv;

import dev.polewski.hittelemetry.analytics.NewWorkoutSet;
import java.util.List;

/**
 * @param totalRows non-blank data rows in the file
 * @param sets importable working sets (rows without reps, e.g. cardio entries, are skipped)
 */
public record ParsedWorkoutLog(int totalRows, List<NewWorkoutSet> sets) {

    public ParsedWorkoutLog {
        sets = List.copyOf(sets);
    }
}
