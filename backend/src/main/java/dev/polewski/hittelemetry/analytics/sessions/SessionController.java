package dev.polewski.hittelemetry.analytics.sessions;

import dev.polewski.hittelemetry.analytics.sessions.SessionMessages.PerformedRangeResult;
import dev.polewski.hittelemetry.analytics.sessions.SessionMessages.SessionDetail;
import dev.polewski.hittelemetry.analytics.sessions.SessionMessages.SetDetail;
import dev.polewski.hittelemetry.analytics.sessions.SessionMessages.UpdatePerformedRangeRequest;
import dev.polewski.hittelemetry.analytics.sessions.SessionMessages.UpdatePerformedRequest;
import dev.polewski.hittelemetry.analytics.sessions.SessionMessages.UpdateSessionRequest;
import dev.polewski.hittelemetry.analytics.sessions.SessionMessages.UpdateSetRequest;
import dev.polewski.hittelemetry.shared.security.CurrentUserProvider;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
class SessionController {

    private final SessionService service;
    private final CurrentUserProvider currentUser;

    SessionController(SessionService service, CurrentUserProvider currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    @GetMapping("/sessions/{id}")
    SessionDetail get(@PathVariable UUID id) {
        return service.get(currentUser.get(), id);
    }

    @PatchMapping("/sessions/{id}")
    SessionDetail updateNotes(@PathVariable UUID id, @Valid @RequestBody UpdateSessionRequest request) {
        return service.updateNotes(currentUser.get(), id, request.normalizedNotes());
    }

    @PatchMapping("/sets/{id}")
    SetDetail updateTut(@PathVariable UUID id, @Valid @RequestBody UpdateSetRequest request) {
        return service.updateTut(currentUser.get(), id, request.tutSeconds());
    }

    @PutMapping("/sets/{id}/performed")
    SetDetail updatePerformed(@PathVariable UUID id, @Valid @RequestBody UpdatePerformedRequest request) {
        return service.updatePerformed(currentUser.get(), id, request.performed());
    }

    @PutMapping("/exercises/{id}/performed")
    PerformedRangeResult updatePerformedInRange(
            @PathVariable UUID id, @Valid @RequestBody UpdatePerformedRangeRequest request) {
        return service.updatePerformedInRange(
                currentUser.get(), id, request.from(), request.to(), request.performed());
    }
}
