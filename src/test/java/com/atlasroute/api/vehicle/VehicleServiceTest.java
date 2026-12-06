package com.atlasroute.api.vehicle;

import com.atlasroute.api.error.ConflictException;
import com.atlasroute.api.error.ResourceNotFoundException;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class VehicleServiceTest {

    private static final Instant CREATED = Instant.parse("2026-12-01T10:00:00Z");
    private static final Instant NOW = Instant.parse("2026-12-06T12:00:00Z");

    private VehicleRepository vehicleRepository;
    private VehicleService vehicleService;

    @BeforeEach
    void setUp() {
        vehicleRepository = mock(VehicleRepository.class);
        vehicleService = new VehicleService(vehicleRepository, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void shouldCreateActiveVehicleWithNormalizedPlate() {
        // Arrange
        when(vehicleRepository.saveAndFlush(any())).thenAnswer(invocation -> withId(invocation.getArgument(0), 5L));
        var request = new VehicleRequest("abc-1d23", new BigDecimal("1500.00"), new BigDecimal("12.500"));

        // Act
        var response = vehicleService.create(request);

        // Assert
        assertThat(response.id()).isEqualTo(5L);
        assertThat(response.plate()).isEqualTo("ABC1D23");
        assertThat(response.active()).isTrue();
        assertThat(response.createdAt()).isEqualTo(NOW);
        assertThat(response.updatedAt()).isEqualTo(NOW);
        verify(vehicleRepository).existsByPlate("ABC1D23");
    }

    @Test
    void shouldThrowConflictWhenPlateIsAlreadyRegistered() {
        // Arrange
        when(vehicleRepository.existsByPlate("ABC1234")).thenReturn(true);
        var request = new VehicleRequest("ABC1234", BigDecimal.TEN, BigDecimal.ONE);

        // Act + Assert
        assertThatThrownBy(() -> vehicleService.create(request))
                .isInstanceOf(ConflictException.class)
                .hasMessage(VehicleService.PLATE_ALREADY_REGISTERED);
        verify(vehicleRepository, never()).saveAndFlush(any());
    }

    @Test
    void shouldThrowConflictWhenConcurrentCreateHitsUniqueConstraint() {
        // Arrange
        when(vehicleRepository.saveAndFlush(any())).thenThrow(uniqueViolation(VehicleService.PLATE_UNIQUE_CONSTRAINT));
        var request = new VehicleRequest("ABC1234", BigDecimal.TEN, BigDecimal.ONE);

        // Act + Assert
        assertThatThrownBy(() -> vehicleService.create(request))
                .isInstanceOf(ConflictException.class)
                .hasMessage(VehicleService.PLATE_ALREADY_REGISTERED);
    }

    @Test
    void shouldRethrowOtherIntegrityViolations() {
        // Arrange
        var other = uniqueViolation("ck_vehicles_weight_capacity_positive");
        when(vehicleRepository.saveAndFlush(any())).thenThrow(other);
        var request = new VehicleRequest("ABC1234", BigDecimal.TEN, BigDecimal.ONE);

        // Act + Assert
        assertThatThrownBy(() -> vehicleService.create(request)).isSameAs(other);
    }

    @Test
    void shouldThrowNotFoundWhenVehicleDoesNotExist() {
        // Arrange
        when(vehicleRepository.findById(99L)).thenReturn(Optional.empty());

        // Act + Assert
        assertThatThrownBy(() -> vehicleService.findById(99L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Veículo com id 99 não encontrado(a).");
    }

    @Test
    void shouldListAllWhenActiveFilterIsAbsentAndFilterWhenPresent() {
        // Arrange
        var pageable = PageRequest.of(1, 5, Sort.by("id"));
        when(vehicleRepository.findAll(any(Pageable.class))).thenReturn(new PageImpl<>(List.of(existing(1L, "ABC1234"))));
        when(vehicleRepository.findByActive(anyBoolean(), any())).thenReturn(new PageImpl<>(List.of()));

        // Act
        var all = vehicleService.list(1, 5, null);
        var inactive = vehicleService.list(1, 5, false);

        // Assert
        assertThat(all.getContent()).extracting(VehicleResponse::plate).containsExactly("ABC1234");
        assertThat(inactive.getContent()).isEmpty();
        verify(vehicleRepository).findAll(pageable);
        verify(vehicleRepository).findByActive(false, pageable);
    }

    @Test
    void shouldUpdatePlateAndCapacities() {
        // Arrange
        var vehicle = existing(3L, "ABC1234");
        when(vehicleRepository.findById(3L)).thenReturn(Optional.of(vehicle));
        when(vehicleRepository.saveAndFlush(vehicle)).thenReturn(vehicle);
        var request = new VehicleRequest("xyz9a87", new BigDecimal("2000.00"), new BigDecimal("20.000"));

        // Act
        var response = vehicleService.update(3L, request);

        // Assert
        assertThat(response.plate()).isEqualTo("XYZ9A87");
        assertThat(response.weightCapacityKg()).isEqualByComparingTo("2000");
        assertThat(response.volumeCapacityM3()).isEqualByComparingTo("20");
        assertThat(response.createdAt()).isEqualTo(CREATED);
        assertThat(response.updatedAt()).isEqualTo(NOW);
        verify(vehicleRepository).existsByPlateAndIdNot("XYZ9A87", 3L);
    }

    @Test
    void shouldThrowConflictWhenUpdatingToPlateOfAnotherVehicle() {
        // Arrange
        var vehicle = existing(3L, "ABC1234");
        when(vehicleRepository.findById(3L)).thenReturn(Optional.of(vehicle));
        when(vehicleRepository.existsByPlateAndIdNot("XYZ9876", 3L)).thenReturn(true);
        var request = new VehicleRequest("XYZ9876", BigDecimal.TEN, BigDecimal.ONE);

        // Act + Assert
        assertThatThrownBy(() -> vehicleService.update(3L, request)).isInstanceOf(ConflictException.class);
        assertThat(vehicle.getPlate()).isEqualTo("ABC1234");
    }

    @Test
    void shouldThrowNotFoundWhenUpdatingMissingVehicle() {
        // Arrange
        when(vehicleRepository.findById(99L)).thenReturn(Optional.empty());
        var request = new VehicleRequest("ABC1234", BigDecimal.TEN, BigDecimal.ONE);

        // Act + Assert
        assertThatThrownBy(() -> vehicleService.update(99L, request)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void shouldDeactivateAndKeepTimestampWhenAlreadyInactive() {
        // Arrange
        var vehicle = existing(3L, "ABC1234");
        when(vehicleRepository.findById(3L)).thenReturn(Optional.of(vehicle));

        // Act
        vehicleService.deactivate(3L);
        var afterFirst = vehicle.getUpdatedAt();
        vehicleService.deactivate(3L);

        // Assert
        assertThat(vehicle.isActive()).isFalse();
        assertThat(afterFirst).isEqualTo(NOW);
        assertThat(vehicle.getUpdatedAt()).isEqualTo(NOW);
    }

    @Test
    void shouldActivateInactiveVehicle() {
        // Arrange
        var vehicle = existing(3L, "ABC1234");
        vehicle.deactivate(CREATED);
        when(vehicleRepository.findById(3L)).thenReturn(Optional.of(vehicle));

        // Act
        var response = vehicleService.activate(3L);

        // Assert
        assertThat(response.active()).isTrue();
        assertThat(response.updatedAt()).isEqualTo(NOW);
    }

    @Test
    void shouldNotChangeTimestampWhenActivatingActiveVehicle() {
        // Arrange
        var vehicle = existing(3L, "ABC1234");
        when(vehicleRepository.findById(3L)).thenReturn(Optional.of(vehicle));

        // Act
        var response = vehicleService.activate(3L);

        // Assert
        assertThat(response.active()).isTrue();
        assertThat(response.updatedAt()).isEqualTo(CREATED);
    }

    private static Vehicle existing(Long id, String plate) {
        return withId(new Vehicle(plate, new BigDecimal("1000.00"), new BigDecimal("10.000"), CREATED), id);
    }

    private static Vehicle withId(Vehicle vehicle, Long id) {
        ReflectionTestUtils.setField(vehicle, "id", id);
        return vehicle;
    }

    private static DataIntegrityViolationException uniqueViolation(String constraint) {
        var cause = new ConstraintViolationException("violation", new SQLException("violation"), constraint);
        return new DataIntegrityViolationException("violation", cause);
    }
}
