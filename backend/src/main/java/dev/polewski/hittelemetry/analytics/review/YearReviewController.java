package dev.polewski.hittelemetry.analytics.review;

import dev.polewski.hittelemetry.shared.security.CurrentUserProvider;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/year-reviews")
class YearReviewController {

    private final YearReviewService service;
    private final CurrentUserProvider currentUser;

    YearReviewController(YearReviewService service, CurrentUserProvider currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    /** Years that can be reviewed, most recent first. */
    @GetMapping
    List<Integer> years() {
        return service.years(currentUser.get());
    }

    @GetMapping("/{year}")
    YearReview review(@PathVariable @Min(1900) @Max(9999) int year) {
        return service.review(currentUser.get(), year);
    }
}
