package dev.polewski.hittelemetry.analytics.copies;

import dev.polewski.hittelemetry.analytics.copies.CopySuggestionMessages.CopySuggestion;
import dev.polewski.hittelemetry.analytics.copies.CopySuggestionMessages.DismissRequest;
import dev.polewski.hittelemetry.analytics.copies.CopySuggestionMessages.DismissedRun;
import dev.polewski.hittelemetry.shared.security.CurrentUserProvider;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/copy-suggestions")
class CopySuggestionController {

    private final CopySuggestionService service;
    private final CurrentUserProvider currentUser;

    CopySuggestionController(CopySuggestionService service, CurrentUserProvider currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    @GetMapping
    List<CopySuggestion> suggestions() {
        return service.suggestions(currentUser.get());
    }

    @PostMapping("/dismissals")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void dismiss(@Valid @RequestBody DismissRequest request) {
        service.dismiss(currentUser.get(), request.exerciseId(), request.originalDate(), request.to());
    }

    @GetMapping("/dismissals")
    List<DismissedRun> dismissals() {
        return service.dismissedRuns(currentUser.get());
    }

    @DeleteMapping("/dismissals/{exerciseId}/{originalDate}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void undoDismissal(@PathVariable UUID exerciseId,
            @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate originalDate) {
        service.undoDismissal(currentUser.get(), exerciseId, originalDate);
    }
}
