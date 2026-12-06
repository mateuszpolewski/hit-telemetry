package dev.polewski.hittelemetry.analytics.copies;

import dev.polewski.hittelemetry.analytics.copies.CopySuggestionMessages.CopySuggestion;
import dev.polewski.hittelemetry.analytics.copies.CopySuggestionMessages.DismissRequest;
import dev.polewski.hittelemetry.shared.security.CurrentUserProvider;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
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
}
