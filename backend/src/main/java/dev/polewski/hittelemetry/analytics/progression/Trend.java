package dev.polewski.hittelemetry.analytics.progression;

import java.time.LocalDate;

/** Where an exercise stands relative to its e1RM record. */
sealed interface Trend {

    /** Fewer than two sessions with an e1RM: nothing to compare yet. */
    record InsufficientData(int ratedSessions) implements Trend {}

    /** The record is recent enough: fewer than {@link ProgressionAnalyzer#PLATEAU_SESSIONS} sessions without one. */
    record Progressing(int sessionsSinceRecord, LocalDate lastRecordDate) implements Trend {}

    /** No new e1RM record for at least {@link ProgressionAnalyzer#PLATEAU_SESSIONS} consecutive sessions. */
    record Plateau(int sessionsSinceRecord, LocalDate lastRecordDate) implements Trend {}
}
