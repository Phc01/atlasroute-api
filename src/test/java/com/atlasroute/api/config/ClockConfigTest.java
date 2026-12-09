package com.atlasroute.api.config;

import org.junit.jupiter.api.RepeatedTest;

import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class ClockConfigTest {

    @RepeatedTest(20)
    void shouldTickInMicrosecondsLikePostgresTimestamps() {
        // Arrange
        var clock = new ClockConfig().clock();

        // Act
        var now = clock.instant();

        // Assert: o PostgreSQL guarda microssegundos; com nanos o POST e o GET devolveriam horários diferentes
        assertThat(now.getNano() % 1_000).isZero();
        assertThat(clock.getZone()).isEqualTo(ZoneOffset.UTC);
    }
}
