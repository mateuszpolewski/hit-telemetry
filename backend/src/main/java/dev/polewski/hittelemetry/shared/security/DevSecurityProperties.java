package dev.polewski.hittelemetry.shared.security;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("hit.security.dev")
public record DevSecurityProperties(@NotNull UUID defaultUserId) {}
