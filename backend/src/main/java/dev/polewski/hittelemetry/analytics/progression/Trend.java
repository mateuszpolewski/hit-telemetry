package dev.polewski.hittelemetry.analytics.progression;

import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/** Where an exercise stands relative to its e1RM record. */
sealed interface Trend {

    /** Fewer than two sessions with an e1RM: nothing to compare yet. */
    record InsufficientData(int ratedSessions) implements Trend {}

    /** The record is recent enough: fewer than {@link ProgressionAnalyzer#PLATEAU_SESSIONS} sessions without one. */
    record Progressing(int sessionsSinceRecord, LocalDate lastRecordDate) implements Trend {}

    /** No new e1RM record for at least {@link ProgressionAnalyzer#PLATEAU_SESSIONS} consecutive sessions. */
    record Plateau(int sessionsSinceRecord, LocalDate lastRecordDate) implements Trend {}

    /**
     * Not trained within {@link ProgressionAnalyzer#INACTIVE_AFTER_DAYS} days of the latest workout, so its
     * record history no longer says anything about current progress. {@code lastRecordDate} is null when the
     * exercise has no rated session at all.
     */
    record Inactive(int sessionsSinceRecord, @Nullable LocalDate lastRecordDate) implements Trend {}
}
