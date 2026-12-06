package com.atlasroute.api.vehicle;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class VehicleTest {

    @ParameterizedTest
    @CsvSource({"abc1234, ABC1234", "' ABC-1234 ', ABC1234", "abc1d23, ABC1D23", "Abc-1d23, ABC1D23"})
    void shouldNormalizeTypedPlate(String typed, String expected) {
        // Arrange
        var plate = typed;

        // Act
        var normalized = Vehicle.normalizePlate(plate);

        // Assert
        assertThat(normalized).isEqualTo(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"ıBC1234", "ßB1234", "A-BC1234", "ABC--1234", "ABC1234-", "ABC１234"})
    void shouldKeepPlateUntouchedWhenItIsNotAsciiPlateFormat(String typed) {
        // Arrange
        var plate = typed;

        // Act
        var normalized = Vehicle.normalizePlate(plate);

        // Assert
        assertThat(normalized).isEqualTo(typed.strip()).doesNotMatch(Vehicle.PLATE_PATTERN);
    }
}
