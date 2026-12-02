package dev.polewski.hittelemetry.analytics.progression;

import dev.polewski.hittelemetry.analytics.progression.ProgressionResponses.ExerciseProgression;
import dev.polewski.hittelemetry.analytics.progression.ProgressionResponses.ExerciseSummary;
import dev.polewski.hittelemetry.shared.security.CurrentUserProvider;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/exercises")
class ProgressionController {

    private final ProgressionService service;
    private final CurrentUserProvider currentUser;

    ProgressionController(ProgressionService service, CurrentUserProvider currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    @GetMapping
    List<ExerciseSummary> exercises() {
        return service.exercises(currentUser.get());
    }

    @GetMapping("/{id}/progression")
    ExerciseProgression progression(@PathVariable UUID id) {
        return service.progression(currentUser.get(), id);
    }
}
