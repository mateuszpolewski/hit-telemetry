package dev.polewski.hittelemetry.shared.security;

import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/** Resolves the current tenant from the JWT {@code sub} claim, which must be a UUID. */
@Component
public class CurrentUserProvider {

    public CurrentUser get() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof Jwt jwt)) {
            throw new AuthenticationCredentialsNotFoundException("No authenticated JWT principal");
        }
        return new CurrentUser(parseSubject(jwt.getSubject()));
    }

    static UUID parseSubject(@Nullable String subject) {
        if (subject == null) {
            throw new BadCredentialsException("JWT has no subject");
        }
        try {
            return UUID.fromString(subject);
        } catch (IllegalArgumentException e) {
            throw new BadCredentialsException("JWT subject is not a valid user id", e);
        }
    }
}
