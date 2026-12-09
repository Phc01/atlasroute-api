package com.atlasroute.api.order;

import com.atlasroute.api.customer.Customer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OrderTest {

    private static final Instant CREATED = Instant.parse("2026-12-01T10:00:00Z");
    private static final Instant NOW = Instant.parse("2026-12-09T12:00:00Z");

    @Test
    void shouldStartPendingWithFixedScaleAndNullBlankNotes() {
        // Arrange
        var customer = customer();

        // Act
        var order = new Order(customer, new BigDecimal("150.5"), new BigDecimal("2"), "  ", CREATED);

        // Assert
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PENDING);
        assertThat(order.getWeightKg()).hasToString("150.50");
        assertThat(order.getVolumeM3()).hasToString("2.000");
        assertThat(order.getNotes()).isNull();
        assertThat(order.getCreatedAt()).isEqualTo(CREATED);
        assertThat(order.getUpdatedAt()).isEqualTo(CREATED);
    }

    @Test
    void shouldRefuseToRoundAndKeepOrderUntouched() {
        // Arrange
        var order = new Order(customer(), BigDecimal.TEN, BigDecimal.ONE, "Frágil", CREATED);
        var tooPrecise = new BigDecimal("1.0001");

        // Act + Assert
        assertThatThrownBy(() -> order.update(customer(), new BigDecimal("20"), tooPrecise, "Outra", NOW))
                .isInstanceOf(ArithmeticException.class);
        assertThat(order.getWeightKg()).isEqualByComparingTo("10");
        assertThat(order.getNotes()).isEqualTo("Frágil");
        assertThat(order.getUpdatedAt()).isEqualTo(CREATED);
    }

    @Test
    void shouldCancelPendingOrderOnceAndKeepTimestampWhenCancelledAgain() {
        // Arrange
        var order = new Order(customer(), BigDecimal.TEN, BigDecimal.ONE, null, CREATED);

        // Act
        order.cancel(NOW);
        order.cancel(NOW.plusSeconds(60));

        // Assert
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELED);
        assertThat(order.getUpdatedAt()).isEqualTo(NOW);
    }

    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = {"ASSIGNED", "DELIVERED", "CANCELED"})
    void shouldNotUpdateOrderThatIsNotPending(OrderStatus status) {
        // Arrange
        var order = new Order(customer(), BigDecimal.TEN, BigDecimal.ONE, null, CREATED);
        ReflectionTestUtils.setField(order, "status", status);

        // Act + Assert
        assertThatThrownBy(() -> order.update(customer(), BigDecimal.ONE, BigDecimal.ONE, null, NOW))
                .isInstanceOf(IllegalStateException.class);
        assertThat(order.getWeightKg()).isEqualByComparingTo("10");
    }

    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = {"ASSIGNED", "DELIVERED"})
    void shouldNotCancelOrderAlreadyInRouteOrDelivered(OrderStatus status) {
        // Arrange
        var order = new Order(customer(), BigDecimal.TEN, BigDecimal.ONE, null, CREATED);
        ReflectionTestUtils.setField(order, "status", status);

        // Act + Assert
        assertThatThrownBy(() -> order.cancel(NOW)).isInstanceOf(IllegalStateException.class);
        assertThat(order.getStatus()).isEqualTo(status);
    }

    private static Customer customer() {
        return new Customer("Mercado", "Rua A", BigDecimal.ZERO, BigDecimal.ZERO, CREATED);
    }
}
