package dev.polewski.hittelemetry.analytics.progression;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Derives personal records and the plateau trend from an exercise's session history.
 *
 * <p>The first rated session sets the baseline. A later session is a personal record when its top-set
 * e1RM is strictly greater than every earlier one. With HIT's single set to failure, progress should
 * show up nearly every session, so {@value #PLATEAU_SESSIONS} consecutive sessions without a record
 * count as a plateau. Sessions without an e1RM (zero weight, more than 30 reps) are shown but not rated.
 */
final class ProgressionAnalyzer {

    static final int PLATEAU_SESSIONS = 3;

    private ProgressionAnalyzer() {}

    record Point(SessionTopSet session, boolean personalRecord) {}

    record Progression(List<Point> points, @Nullable BigDecimal bestE1rmKg, Trend trend) {}

    static Progression analyze(List<SessionTopSet> sessions) {
        var chronological = sessions.stream().sorted(Comparator.comparing(SessionTopSet::sessionDate)).toList();
        var points = new ArrayList<Point>(chronological.size());
        BigDecimal best = null;
        LocalDate lastRecordDate = null;
        var sessionsSinceRecord = 0;
        var ratedSessions = 0;

        for (var session : chronological) {
            var e1rm = session.e1rmKg();
            var personalRecord = false;
            if (e1rm != null) {
                ratedSessions++;
                if (best == null || e1rm.compareTo(best) > 0) {
                    personalRecord = best != null;
                    best = e1rm;
                    lastRecordDate = session.sessionDate();
                    sessionsSinceRecord = 0;
                } else {
                    sessionsSinceRecord++;
                }
            }
            points.add(new Point(session, personalRecord));
        }

        return new Progression(List.copyOf(points), best, trend(ratedSessions, sessionsSinceRecord, lastRecordDate));
    }

    private static Trend trend(int ratedSessions, int sessionsSinceRecord, @Nullable LocalDate lastRecordDate) {
        if (ratedSessions < 2 || lastRecordDate == null) {
            return new Trend.InsufficientData(ratedSessions);
        }
        return sessionsSinceRecord >= PLATEAU_SESSIONS
                ? new Trend.Plateau(sessionsSinceRecord, lastRecordDate)
                : new Trend.Progressing(sessionsSinceRecord, lastRecordDate);
    }
}
