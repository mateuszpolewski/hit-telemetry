package dev.polewski.hittelemetry.shared.security;

import dev.polewski.hittelemetry.shared.error.ProblemDetailWriter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Dev-profile filter that authenticates Bearer-less requests with a synthetic JWT, so downstream
 * code resolves the tenant exactly as it would in production.
 */
public class DevAuthenticationFilter extends OncePerRequestFilter {

    public static final String DEV_USER_HEADER = "X-Dev-User-Id";
    private static final Duration TOKEN_LIFETIME = Duration.ofHours(1);

    private final UUID defaultUserId;
    private final ProblemDetailWriter problemDetailWriter;
    private final Clock clock;
    private final SecurityContextHolderStrategy securityContextHolderStrategy =
            SecurityContextHolder.getContextHolderStrategy();

    public DevAuthenticationFilter(UUID defaultUserId, ProblemDetailWriter problemDetailWriter, Clock clock) {
        this.defaultUserId = defaultUserId;
        this.problemDetailWriter = problemDetailWriter;
        this.clock = clock;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (request.getHeader(HttpHeaders.AUTHORIZATION) != null) {
            chain.doFilter(request, response);
            return;
        }

        String header = request.getHeader(DEV_USER_HEADER);
        UUID userId;
        try {
            userId = header == null || header.isBlank() ? defaultUserId : UUID.fromString(header.strip());
        } catch (IllegalArgumentException e) {
            problemDetailWriter.write(request, response, HttpStatus.BAD_REQUEST, "Invalid dev user header",
                    DEV_USER_HEADER + " header must be a valid UUID");
            return;
        }

        var context = securityContextHolderStrategy.createEmptyContext();
        context.setAuthentication(new JwtAuthenticationToken(
                devJwt(userId), List.of(new SimpleGrantedAuthority("ROLE_USER")), userId.toString()));
        securityContextHolderStrategy.setContext(context);
        chain.doFilter(request, response);
    }

    private Jwt devJwt(UUID userId) {
        var issuedAt = clock.instant();
        return Jwt.withTokenValue("dev-" + userId)
                .header("alg", "none")
                .issuer("hit-telemetry-dev")
                .subject(userId.toString())
                .issuedAt(issuedAt)
                .expiresAt(issuedAt.plus(TOKEN_LIFETIME))
                .build();
    }
}
