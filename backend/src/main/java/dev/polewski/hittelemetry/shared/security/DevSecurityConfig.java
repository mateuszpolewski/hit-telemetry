package dev.polewski.hittelemetry.shared.security;

import dev.polewski.hittelemetry.shared.error.ProblemDetailWriter;
import java.time.Clock;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/**
 * Friction-free local authentication. Requests without a Bearer token are authenticated as the
 * user in the {@code X-Dev-User-Id} header, or {@code hit.security.dev.default-user-id}.
 */
@Profile("dev")
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(DevSecurityProperties.class)
class DevSecurityConfig {

    @Bean
    DevAuthenticationFilter devAuthenticationFilter(DevSecurityProperties properties,
            ProblemDetailWriter problemDetailWriter, Clock clock) {
        return new DevAuthenticationFilter(properties.defaultUserId(), problemDetailWriter, clock);
    }

    /** Runs only inside the Spring Security chain, never as a standalone servlet filter. */
    @Bean
    FilterRegistrationBean<DevAuthenticationFilter> devAuthenticationFilterRegistration(DevAuthenticationFilter filter) {
        var registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }
}
