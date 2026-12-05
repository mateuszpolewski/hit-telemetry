package dev.polewski.hittelemetry.analytics.review;

import dev.polewski.hittelemetry.analytics.progression.ExerciseHistories;
import dev.polewski.hittelemetry.shared.error.ResourceNotFoundException;
import dev.polewski.hittelemetry.shared.security.CurrentUser;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class YearReviewService {

    private final ExerciseHistories histories;
    private final YearReviewQueries queries;

    YearReviewService(ExerciseHistories histories, YearReviewQueries queries) {
        this.histories = histories;
        this.queries = queries;
    }

    @Transactional(readOnly = true)
    List<Integer> years(CurrentUser user) {
        return queries.years(user.id());
    }

    /** Records and plateaus are judged as they stood at the end of the year, not as later workouts revised them. */
    @Transactional(readOnly = true)
    YearReview review(CurrentUser user, int year) {
        return YearReviewCalculator.review(year, histories.until(user.id(), LocalDate.of(year, 12, 31)),
                        queries.tutSeconds(user.id(), year))
                .orElseThrow(() -> new ResourceNotFoundException("Year review", year));
    }
}
