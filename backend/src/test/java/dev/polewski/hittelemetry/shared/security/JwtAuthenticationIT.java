package dev.polewski.hittelemetry.shared.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import dev.polewski.hittelemetry.TestcontainersConfiguration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.client.RestClient;

/**
 * Production security, without the dev profile: only valid Bearer tokens get in, and the token's
 * {@code sub} claim is the tenant. Tokens are signed with a test key instead of a real identity provider.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("it")
@Import({TestcontainersConfiguration.class, JwtAuthenticationIT.TestKeys.class})
class JwtAuthenticationIT {

    private static final RSAKey SIGNING_KEY = generateKey();

    @TestConfiguration(proxyBeanMethods = false)
    static class TestKeys {

        @Bean
        JwtDecoder jwtDecoder() throws JOSEException {
            return NimbusJwtDecoder.withPublicKey(SIGNING_KEY.toRSAPublicKey()).build();
        }
    }

    @LocalServerPort
    private int port;

    private RestClient api;

    @BeforeEach
    void setUp() {
        api = RestClient.builder().baseUrl("http://localhost:" + port).build();
    }

    @Test
    void rejectsRequestsWithoutTokenEvenWithDevHeader() {
        var status = api.get().uri("/api/imports")
                .header("X-Dev-User-Id", UUID.randomUUID().toString())
                .exchange((_, response) -> {
                    assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
                    return response.getStatusCode().value();
                });

        assertThat(status).isEqualTo(401);
    }

    @Test
    void rejectsTokensSignedByAnotherKey() {
        var forged = sign(generateKey(), UUID.randomUUID().toString(), Instant.now().plusSeconds(300));

        var status = api.get().uri("/api/imports").header("Authorization", "Bearer " + forged)
                .exchange((_, response) -> response.getStatusCode().value());

        assertThat(status).isEqualTo(401);
    }

    @Test
    void rejectsExpiredTokens() {
        var expired = sign(SIGNING_KEY, UUID.randomUUID().toString(), Instant.now().minusSeconds(600));

        var status = api.get().uri("/api/imports").header("Authorization", "Bearer " + expired)
                .exchange((_, response) -> response.getStatusCode().value());

        assertThat(status).isEqualTo(401);
    }

    @Test
    void scopesDataToTheTokenSubject() {
        var owner = sign(SIGNING_KEY, UUID.randomUUID().toString(), Instant.now().plusSeconds(300));
        var other = sign(SIGNING_KEY, UUID.randomUUID().toString(), Instant.now().plusSeconds(300));

        api.post().uri("/api/imports").header("Authorization", "Bearer " + owner)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("filename", "mine.csv"))
                .retrieve().toBodilessEntity();

        assertThat(listImports(owner)).hasSize(1);
        assertThat(listImports(other)).isEmpty();
    }

    @Test
    void rejectsSubjectsThatAreNotUserIds() {
        var token = sign(SIGNING_KEY, "not-a-uuid", Instant.now().plusSeconds(300));

        var status = api.get().uri("/api/imports").header("Authorization", "Bearer " + token)
                .exchange((_, response) -> response.getStatusCode().value());

        assertThat(status).isEqualTo(401);
    }

    private List<Map<String, Object>> listImports(String token) {
        return api.get().uri("/api/imports").header("Authorization", "Bearer " + token)
                .retrieve().body(new ParameterizedTypeReference<>() {});
    }

    private static String sign(RSAKey key, String subject, Instant expiresAt) {
        var claims = new JWTClaimsSet.Builder()
                .subject(subject)
                .issueTime(Date.from(expiresAt.minusSeconds(900)))
                .expirationTime(Date.from(expiresAt))
                .build();
        var jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID()).build(), claims);
        try {
            jwt.sign(new RSASSASigner(key));
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
        return jwt.serialize();
    }

    private static RSAKey generateKey() {
        try {
            return new RSAKeyGenerator(2048).keyID(UUID.randomUUID().toString()).generate();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }
}
