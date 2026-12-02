package dev.polewski.hittelemetry.shared.security;

import java.util.Objects;
import java.util.UUID;

/** The authenticated tenant on whose behalf a request is executed. */
public record CurrentUser(UUID id) {

    public CurrentUser {
        Objects.requireNonNull(id, "id");
    }
}
