package com.atlasroute.api.error;

import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;

class ConstraintViolationsTest {

    @Test
    void shouldFindConstraintNameInCauseChainIgnoringCase() {
        // Arrange
        var hibernate = new ConstraintViolationException("violation", new SQLException("violation"), "UK_VEHICLES_PLATE");
        var ex = new DataIntegrityViolationException("violation", new RuntimeException(hibernate));

        // Act
        var name = ConstraintViolations.constraintName(ex);
        var matches = ConstraintViolations.isViolationOf(ex, "uk_vehicles_plate");
        var other = ConstraintViolations.isViolationOf(ex, "uk_users_email");

        // Assert
        assertThat(name).contains("UK_VEHICLES_PLATE");
        assertThat(matches).isTrue();
        assertThat(other).isFalse();
    }

    @Test
    void shouldReturnEmptyWhenThereIsNoHibernateViolation() {
        // Arrange
        var ex = new DataIntegrityViolationException("violation", new SQLException("violation"));

        // Act
        var name = ConstraintViolations.constraintName(ex);

        // Assert
        assertThat(name).isEmpty();
        assertThat(ConstraintViolations.isViolationOf(ex, "uk_users_email")).isFalse();
    }
}
