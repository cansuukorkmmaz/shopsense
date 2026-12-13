package io.github.cansuukorkmmaz.shopsense.auth;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.cansuukorkmmaz.shopsense.support.TestData;
import io.github.cansuukorkmmaz.shopsense.user.Role;
import io.github.cansuukorkmmaz.shopsense.user.User;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class JwtServiceTest {

    private static final String SECRET = Base64.getEncoder()
            .encodeToString("0123456789abcdef0123456789abcdef".getBytes());
    private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");

    private final JwtProperties properties = new JwtProperties(SECRET, Duration.ofHours(1), "shopsense");
    private final JwtService service = new JwtService(properties, Clock.fixed(NOW, ZoneOffset.UTC));
    private final User user = TestData.user(42, Role.ADMIN);

    @Test
    void issuedTokenParsesBackToTheSamePrincipal() {
        String token = service.issueToken(user);

        assertThat(service.parse(token))
                .contains(new AuthenticatedUser(42L, "user42@example.com", Role.ADMIN));
        assertThat(service.expiresInSeconds()).isEqualTo(3600);
    }

    @Test
    void expiredTokenIsRejected() {
        String token = service.issueToken(user);
        JwtService later = new JwtService(properties, Clock.fixed(NOW.plus(Duration.ofHours(2)), ZoneOffset.UTC));

        assertThat(later.parse(token)).isEmpty();
    }

    @Test
    void tokenSignedWithAnotherKeyIsRejected() {
        String otherSecret = Base64.getEncoder().encodeToString("another-secret-another-secret-123".getBytes());
        JwtService other = new JwtService(new JwtProperties(otherSecret, Duration.ofHours(1), "shopsense"),
                Clock.fixed(NOW, ZoneOffset.UTC));

        assertThat(service.parse(other.issueToken(user))).isEmpty();
    }

    @Test
    void tamperedOrGarbageTokensAreRejected() {
        String token = service.issueToken(user);
        String tampered = token.substring(0, token.length() - 4) + "abcd";

        assertThat(service.parse(tampered)).isEmpty();
        assertThat(service.parse("not-a-jwt")).isEmpty();
        assertThat(service.parse("")).isEmpty();
    }

    @Test
    void randomKeyIsUsedWhenNoSecretIsConfigured() {
        JwtService generated = new JwtService(new JwtProperties("", null, null), Clock.fixed(NOW, ZoneOffset.UTC));

        assertThat(generated.parse(generated.issueToken(user))).isPresent();
        assertThat(service.parse(generated.issueToken(user))).isEmpty();
    }
}
