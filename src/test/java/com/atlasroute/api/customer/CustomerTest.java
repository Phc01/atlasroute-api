package com.atlasroute.api.customer;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CustomerTest {

    private static final Instant NOW = Instant.parse("2026-12-09T12:00:00Z");

    @Test
    void shouldKeepCoordinatesWithSixDecimalPlacesSoResponseMatchesDatabase() {
        // Arrange
        var latitude = new BigDecimal("-23.55");
        var longitude = new BigDecimal("-46");

        // Act
        var customer = new Customer("Mercado", "Rua A", latitude, longitude, NOW);

        // Assert
        assertThat(customer.getLatitude()).hasToString("-23.550000");
        assertThat(customer.getLongitude()).hasToString("-46.000000");
    }

    @Test
    void shouldRefuseToRoundCoordinatesWithMoreThanSixDecimalPlaces() {
        // Arrange
        var customer = new Customer("Mercado", "Rua A", BigDecimal.ZERO, BigDecimal.ZERO, NOW);
        var tooPrecise = new BigDecimal("90.0000004");

        // Act + Assert: o banco arredondaria em silêncio, então a entidade recusa antes
        assertThatThrownBy(() -> new Customer("Mercado", "Rua A", tooPrecise, BigDecimal.ZERO, NOW))
                .isInstanceOf(ArithmeticException.class);
        assertThatThrownBy(() -> customer.update("Outro", "Rua B", BigDecimal.ONE, tooPrecise, NOW))
                .isInstanceOf(ArithmeticException.class);
        assertThat(customer.getName()).isEqualTo("Mercado");
        assertThat(customer.getLatitude()).isEqualByComparingTo("0");
    }

    @Test
    void shouldStripNameAndAddress() {
        // Arrange
        var name = "  Mercado Central ";
        var address = " Rua A, 100  ";

        // Act
        var customer = new Customer(name, address, BigDecimal.ONE, BigDecimal.ONE, NOW);

        // Assert
        assertThat(customer.getName()).isEqualTo("Mercado Central");
        assertThat(customer.getAddress()).isEqualTo("Rua A, 100");
    }
}
