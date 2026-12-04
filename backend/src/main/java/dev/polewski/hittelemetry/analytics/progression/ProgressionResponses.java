package dev.polewski.hittelemetry.analytics.progression;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** JSON shapes of the progression API. */
final class ProgressionResponses {

    private ProgressionResponses() {}

    record TrendResponse(String status, @Nullable Integer sessionsSinceRecord, @Nullable LocalDate lastRecordDate) {

        static TrendResponse from(Trend trend) {
            return switch (trend) {
                case Trend.InsufficientData _ -> new TrendResponse("INSUFFICIENT_DATA", null, null);
                case Trend.Progressing p -> new TrendResponse("PROGRESSING", p.sessionsSinceRecord(), p.lastRecordDate());
                case Trend.Plateau p -> new TrendResponse("PLATEAU", p.sessionsSinceRecord(), p.lastRecordDate());
                case Trend.Inactive i -> new TrendResponse("INACTIVE", i.sessionsSinceRecord(), i.lastRecordDate());
            };
        }
    }

    record ExerciseSummary(
            UUID id,
            String name,
            int sessionCount,
            LocalDate firstSessionDate,
            LocalDate lastSessionDate,
            @Nullable BigDecimal latestE1rmKg,
            @Nullable BigDecimal bestE1rmKg,
            TrendResponse trend) {}

    record SessionPoint(
            UUID sessionId,
            LocalDate date,
            BigDecimal weightKg,
            int reps,
            @Nullable Integer tutSeconds,
            @Nullable BigDecimal e1rmKg,
            boolean personalRecord,
            boolean performed) {

        /** A session that was logged but not performed carries no e1RM, so charts show a gap. */
        static SessionPoint from(ProgressionAnalyzer.Point point) {
            var s = point.session();
            return new SessionPoint(s.sessionId(), s.sessionDate(), s.weightKg(), s.reps(), s.tutSeconds(),
                    s.ratedE1rmKg(), point.personalRecord(), s.performed());
        }
    }

    record ExerciseProgression(
            UUID id,
            String name,
            @Nullable BigDecimal bestE1rmKg,
            TrendResponse trend,
            List<SessionPoint> sessions) {}
}
