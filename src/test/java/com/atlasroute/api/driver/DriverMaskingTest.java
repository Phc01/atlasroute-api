package com.atlasroute.api.driver;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class DriverMaskingTest {

    private static final String LICENSE = "12345678901";

    @Test
    void shouldMaskLicenseNumberInRequestsToString() {
        // Arrange
        var create = new DriverRequest(4L, "Ana", LICENSE);
        var update = new DriverUpdateRequest("Ana", LICENSE);

        // Act
        var createText = create.toString();
        var updateText = update.toString();

        // Assert
        assertThat(createText).contains("licenseNumber=***", "userId=4", "Ana").doesNotContain(LICENSE);
        assertThat(updateText).contains("licenseNumber=***", "Ana").doesNotContain(LICENSE);
    }

    @Test
    void shouldMaskLicenseNumberInResponseToString() {
        // Arrange
        var now = Instant.parse("2026-12-06T12:00:00Z");
        var response = new DriverResponse(9L, 4L, "ana@atlasroute.com", "Ana", LICENSE, true, now, now);

        // Act
        var text = response.toString();

        // Assert
        assertThat(text).contains("licenseNumber=***", "ana@atlasroute.com", "active=true").doesNotContain(LICENSE);
    }
}
