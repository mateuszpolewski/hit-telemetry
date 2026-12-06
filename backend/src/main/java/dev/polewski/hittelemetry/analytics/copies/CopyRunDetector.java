package dev.polewski.hittelemetry.analytics.copies;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Finds runs of consecutive sessions of one exercise whose sets (top set and drop sets, in order) are
 * identical. The first session of a run is taken as the real one; the rest are the suspected copies.
 */
final class CopyRunDetector {

    /** One logged set, compared by value: 80 and 80.00 kg are the same weight (kept as plain 80, not 8E+1). */
    record SetValue(BigDecimal weightKg, int reps) {

        SetValue {
            weightKg = new BigDecimal(weightKg.stripTrailingZeros().toPlainString());
        }
    }

    /**
     * One session of the exercise.
     *
     * @param performed whether any of its sets still counts; fully excluded sessions keep a run together
     *     but are not suggested again
     */
    record LoggedSession(UUID sessionId, LocalDate date, List<SetValue> sets, boolean performed) {}

    /**
     * @param originalDate the run's first session, assumed real; identifies the run
     * @param from first copy still counted as performed
     * @param to last copy still counted as performed
     * @param sessionCount copies still counted as performed
     */
    record CopyRun(LocalDate originalDate, List<SetValue> sets, LocalDate from, LocalDate to, int sessionCount) {}

    private CopyRunDetector() {}

    /** @param sessions one exercise's sessions in chronological order */
    static List<CopyRun> detect(List<LoggedSession> sessions, int minRun) {
        var runs = new ArrayList<CopyRun>();
        var start = 0;
        for (var i = 1; i <= sessions.size(); i++) {
            if (i < sessions.size() && sessions.get(i).sets().equals(sessions.get(start).sets())) {
                continue;
            }
            if (i - start >= minRun) {
                var copies = sessions.subList(start + 1, i).stream().filter(LoggedSession::performed).toList();
                if (!copies.isEmpty()) {
                    var original = sessions.get(start);
                    runs.add(new CopyRun(original.date(), original.sets(), copies.getFirst().date(),
                            copies.getLast().date(), copies.size()));
                }
            }
            start = i;
        }
        return runs;
    }
}
