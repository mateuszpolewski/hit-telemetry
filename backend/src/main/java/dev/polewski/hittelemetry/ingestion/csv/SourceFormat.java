package dev.polewski.hittelemetry.ingestion.csv;

import java.util.Arrays;
import java.util.Set;

/**
 * The app a CSV was exported from, recognized from its header rather than its file name, which says
 * nothing reliable about the contents. Each app is matched by a combination of columns only its export
 * has; anything else, including a file that matches more than one app, is {@link #GENERIC}.
 */
public enum SourceFormat {
    FITNOTES(Set.of("category", "weightunit", "distanceunit")),
    STRONG(Set.of("workoutname", "exercisename", "setorder")),
    HEVY(Set.of("exercisetitle", "setindex", "settype")),
    /** The documented format: only its own columns, with the weight in kilograms. */
    HIT_TELEMETRY(Set.of("date", "exercise", "weightkg", "reps")),
    GENERIC(Set.of());

    private static final Set<String> HIT_TELEMETRY_COLUMNS =
            Set.of("date", "exercise", "weightkg", "reps", "tutseconds", "reachedfailure", "notes");

    private final Set<String> signature;

    SourceFormat(Set<String> signature) {
        this.signature = signature;
    }

    /** @param headers normalized header names (lower case, letters and digits only) */
    static SourceFormat detect(Set<String> headers) {
        var matches = Arrays.stream(values())
                .filter(format -> format != GENERIC && format.matches(headers))
                .toList();
        return matches.size() == 1 ? matches.getFirst() : GENERIC;
    }

    private boolean matches(Set<String> headers) {
        return headers.containsAll(signature)
                && (this != HIT_TELEMETRY || HIT_TELEMETRY_COLUMNS.containsAll(headers));
    }
}
