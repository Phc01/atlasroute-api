package com.atlasroute.api.vehicle;

import com.atlasroute.api.TestcontainersConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
class VehicleRepositoryTest {

    private static final Instant NOW = Instant.parse("2026-12-06T12:00:00Z");

    @Autowired
    private VehicleRepository vehicleRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void cleanUp() {
        vehicleRepository.deleteAllInBatch();
    }

    @Test
    void shouldSaveVehicleWithCapacitiesAndTimestamps() {
        // Arrange
        var vehicle = new Vehicle("abc-1d23", new BigDecimal("1500.50"), new BigDecimal("12.345"), NOW);

        // Act
        var saved = vehicleRepository.saveAndFlush(vehicle);
        var found = vehicleRepository.findById(saved.getId());

        // Assert
        assertThat(found).isPresent();
        assertThat(found.get().getPlate()).isEqualTo("ABC1D23");
        assertThat(found.get().getWeightCapacityKg()).isEqualByComparingTo("1500.50");
        assertThat(found.get().getVolumeCapacityM3()).isEqualByComparingTo("12.345");
        assertThat(found.get().isActive()).isTrue();
        assertThat(found.get().getCreatedAt()).isEqualTo(NOW);
        assertThat(found.get().getUpdatedAt()).isEqualTo(NOW);
    }

    @Test
    void shouldTellWhetherPlateBelongsToAnotherVehicle() {
        // Arrange
        var saved = vehicleRepository.saveAndFlush(vehicle("ABC1234"));

        // Act
        var existsForAnyone = vehicleRepository.existsByPlate("ABC1234");
        var existsForOther = vehicleRepository.existsByPlateAndIdNot("ABC1234", saved.getId());
        var existsForNobody = vehicleRepository.existsByPlate("XYZ9876");

        // Assert
        assertThat(existsForAnyone).isTrue();
        assertThat(existsForOther).isFalse();
        assertThat(existsForNobody).isFalse();
    }

    @Test
    void shouldFilterByActiveOrderedById() {
        // Arrange
        var first = vehicleRepository.saveAndFlush(vehicle("AAA1111"));
        var inactive = vehicle("BBB2222");
        inactive.deactivate(NOW);
        vehicleRepository.saveAndFlush(inactive);
        var third = vehicleRepository.saveAndFlush(vehicle("CCC3333"));

        // Act
        var page = vehicleRepository.findByActive(true, PageRequest.of(0, 10, Sort.by("id")));

        // Assert
        assertThat(page.getContent()).extracting(Vehicle::getId).containsExactly(first.getId(), third.getId());
        assertThat(page.getTotalElements()).isEqualTo(2);
    }

    @Test
    void shouldRejectDuplicatePlateWithNamedConstraint() {
        // Arrange
        vehicleRepository.saveAndFlush(vehicle("ABC1234"));
        var duplicate = vehicle("abc-1234");

        // Act + Assert
        assertThatThrownBy(() -> vehicleRepository.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class)
                .cause()
                .isInstanceOfSatisfying(org.hibernate.exception.ConstraintViolationException.class,
                        violation -> assertThat(violation.getConstraintName())
                                .isEqualToIgnoringCase(VehicleService.PLATE_UNIQUE_CONSTRAINT));
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc1234", "ABC-1234", "AB12345", "ABCD123", "ABC12345", " ABC1234"})
    void shouldRejectPlateOutsideFormatInsertedOutsideTheApplication(String plate) {
        // Arrange
        var sql = "INSERT INTO vehicles (plate, weight_capacity_kg, volume_capacity_m3, created_at, updated_at) "
                + "VALUES (?, 1000, 10, now(), now())";

        // Act + Assert
        assertThatThrownBy(() -> jdbcTemplate.update(sql, plate))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0, 10", "-1, 10", "1000, 0", "1000, -0.5"})
    void shouldRejectNonPositiveCapacities(String capacities) {
        // Arrange
        var values = capacities.split(", ");
        var sql = "INSERT INTO vehicles (plate, weight_capacity_kg, volume_capacity_m3, created_at, updated_at) "
                + "VALUES ('ABC1234', ?, ?, now(), now())";

        // Act + Assert
        assertThatThrownBy(() -> jdbcTemplate.update(sql, new BigDecimal(values[0]), new BigDecimal(values[1])))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_vehicles_");
    }

    private static Vehicle vehicle(String plate) {
        return new Vehicle(plate, new BigDecimal("1000.00"), new BigDecimal("10.000"), NOW);
    }
}
