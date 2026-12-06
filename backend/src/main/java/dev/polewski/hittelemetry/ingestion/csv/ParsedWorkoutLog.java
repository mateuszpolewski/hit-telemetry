package dev.polewski.hittelemetry.ingestion.csv;

import dev.polewski.hittelemetry.analytics.NewWorkoutSet;
import java.util.Comparator;
import java.util.List;

/**
 * @param format the app the file was exported from
 * @param totalRows non-blank data rows in the file
 * @param sets importable working sets (rows without reps, e.g. cardio entries, are skipped)
 */
public record ParsedWorkoutLog(SourceFormat format, int totalRows, List<NewWorkoutSet> sets) {

    public ParsedWorkoutLog {
        sets = List.copyOf(sets);
    }

    public FileContents contents() {
        var dates = sets.stream().map(NewWorkoutSet::sessionDate).toList();
        return new FileContents(format,
                dates.stream().min(Comparator.naturalOrder()).orElse(null),
                dates.stream().max(Comparator.naturalOrder()).orElse(null));
    }
}
