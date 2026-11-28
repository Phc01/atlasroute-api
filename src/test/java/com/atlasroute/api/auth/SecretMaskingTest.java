package com.atlasroute.api.auth;

import com.atlasroute.api.user.AdminProperties;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class SecretMaskingTest {

    private static final String SECRET = "segredo-de-teste-com-pelo-menos-32-bytes!";
    private static final String TOKEN = "eyJhbGciOiJIUzI1NiJ9.payload.assinatura";

    @Test
    void shouldMaskJwtSecretInToString() {
        // Arrange
        var properties = new JwtProperties(SECRET, Duration.ofHours(1), "atlasroute-api");

        // Act
        var text = properties.toString();

        // Assert
        assertThat(text).contains("secret=***", "atlasroute-api").doesNotContain(SECRET);
    }

    @Test
    void shouldMaskAccessTokenInLoginResponseToString() {
        // Arrange
        var response = LoginResponse.bearer(TOKEN, 3600);

        // Act
        var text = response.toString();

        // Assert
        assertThat(text).contains("accessToken=***", "Bearer", "3600").doesNotContain(TOKEN);
    }

    @Test
    void shouldMaskTokenValueInAccessTokenToString() {
        // Arrange
        var now = Instant.parse("2026-11-28T20:00:00Z");
        var token = new JwtService.AccessToken(TOKEN, now, now.plus(Duration.ofHours(1)));

        // Act
        var text = token.toString();

        // Assert
        assertThat(text).contains("value=***", "2026-11-28T20:00:00Z").doesNotContain(TOKEN);
    }

    @Test
    void shouldMaskAdminPasswordInToString() {
        // Arrange
        var properties = new AdminProperties("Admin", "admin@atlasroute.com", "senha-admin-123");

        // Act
        var text = properties.toString();

        // Assert
        assertThat(text).contains("password=***").doesNotContain("senha-admin-123");
    }
}
