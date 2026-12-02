package dev.polewski.hittelemetry.shared.security;

import static org.assertj.core.api.Assertions.assertThat;

import dev.polewski.hittelemetry.shared.error.ProblemDetailWriter;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import tools.jackson.databind.json.JsonMapper;

class DevAuthenticationFilterTest {

    private static final UUID DEFAULT_USER = UUID.fromString("00000000-0000-0000-0000-000000000001");

    private final DevAuthenticationFilter filter = new DevAuthenticationFilter(
            DEFAULT_USER, new ProblemDetailWriter(JsonMapper.builder().build()),
            Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC));
    private final CurrentUserProvider currentUserProvider = new CurrentUserProvider();

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void authenticatesAsDefaultUserWhenNoHeaderPresent() throws Exception {
        var resolved = new AtomicReference<CurrentUser>();

        filter.doFilter(new MockHttpServletRequest(), new MockHttpServletResponse(),
                (_, _) -> resolved.set(currentUserProvider.get()));

        assertThat(resolved.get()).isEqualTo(new CurrentUser(DEFAULT_USER));
    }

    @Test
    void authenticatesAsUserFromDevHeader() throws Exception {
        var userId = UUID.randomUUID();
        var request = new MockHttpServletRequest();
        request.addHeader(DevAuthenticationFilter.DEV_USER_HEADER, userId.toString());
        var resolved = new AtomicReference<CurrentUser>();

        filter.doFilter(request, new MockHttpServletResponse(), (_, _) -> resolved.set(currentUserProvider.get()));

        assertThat(resolved.get().id()).isEqualTo(userId);
    }

    @Test
    void leavesBearerTokenRequestsToResourceServer() throws Exception {
        var request = new MockHttpServletRequest();
        request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer real-token");
        var authentication = new AtomicReference<Authentication>();

        filter.doFilter(request, new MockHttpServletResponse(),
                (_, _) -> authentication.set(SecurityContextHolder.getContext().getAuthentication()));

        assertThat(authentication.get()).isNull();
    }

    @Test
    void rejectsMalformedDevHeaderWithProblemDetail() throws Exception {
        var request = new MockHttpServletRequest("GET", "/api/import-jobs");
        request.addHeader(DevAuthenticationFilter.DEV_USER_HEADER, "not-a-uuid");
        var response = new MockHttpServletResponse();
        var chainInvoked = new AtomicReference<>(false);

        filter.doFilter(request, response, (_, _) -> chainInvoked.set(true));

        assertThat(chainInvoked.get()).isFalse();
        assertThat(response.getStatus()).isEqualTo(400);
        assertThat(response.getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        assertThat(response.getContentAsString())
                .contains("\"status\":400")
                .contains("\"instance\":\"/api/import-jobs\"");
    }
}
