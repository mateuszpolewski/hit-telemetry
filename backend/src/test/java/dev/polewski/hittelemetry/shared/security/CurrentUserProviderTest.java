package dev.polewski.hittelemetry.shared.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.context.SecurityContextHolder;

class CurrentUserProviderTest {

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void parsesUuidSubject() {
        var id = UUID.randomUUID();
        assertThat(CurrentUserProvider.parseSubject(id.toString())).isEqualTo(id);
    }

    @Test
    void rejectsNonUuidSubject() {
        assertThatThrownBy(() -> CurrentUserProvider.parseSubject("auth0|abc"))
                .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void rejectsMissingSubject() {
        assertThatThrownBy(() -> CurrentUserProvider.parseSubject(null))
                .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void failsWithoutAuthentication() {
        assertThatThrownBy(() -> new CurrentUserProvider().get())
                .isInstanceOf(AuthenticationCredentialsNotFoundException.class);
    }
}
