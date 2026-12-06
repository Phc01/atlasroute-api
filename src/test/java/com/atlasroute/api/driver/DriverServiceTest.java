package com.atlasroute.api.driver;

import com.atlasroute.api.error.ConflictException;
import com.atlasroute.api.error.ResourceNotFoundException;
import com.atlasroute.api.user.Role;
import com.atlasroute.api.user.User;
import com.atlasroute.api.user.UserRepository;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.test.util.ReflectionTestUtils;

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

class DriverServiceTest {

    private static final Instant CREATED = Instant.parse("2026-12-01T10:00:00Z");
    private static final Instant NOW = Instant.parse("2026-12-06T12:00:00Z");

    private DriverRepository driverRepository;
    private UserRepository userRepository;
    private DriverService driverService;

    @BeforeEach
    void setUp() {
        driverRepository = mock(DriverRepository.class);
        userRepository = mock(UserRepository.class);
        driverService = new DriverService(driverRepository, userRepository, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void shouldCreateDriverForDriverUser() {
        // Arrange
        when(userRepository.findById(4L)).thenReturn(Optional.of(user(4L, Role.DRIVER)));
        when(driverRepository.saveAndFlush(any())).thenAnswer(invocation -> withId(invocation.getArgument(0), 9L));
        var request = new DriverRequest(4L, "Ana Souza", "12345678901");

        // Act
        var response = driverService.create(request);

        // Assert
        assertThat(response.id()).isEqualTo(9L);
        assertThat(response.userId()).isEqualTo(4L);
        assertThat(response.email()).isEqualTo("user4@atlasroute.com");
        assertThat(response.name()).isEqualTo("Ana Souza");
        assertThat(response.licenseNumber()).isEqualTo("12345678901");
        assertThat(response.active()).isTrue();
        assertThat(response.createdAt()).isEqualTo(NOW);
    }

    @Test
    void shouldThrowNotFoundWhenUserDoesNotExist() {
        // Arrange
        when(userRepository.findById(4L)).thenReturn(Optional.empty());
        var request = new DriverRequest(4L, "Ana", "12345678901");

        // Act + Assert
        assertThatThrownBy(() -> driverService.create(request))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Usuário com id 4 não encontrado(a).");
        verify(driverRepository, never()).saveAndFlush(any());
    }

    @Test
    void shouldThrowConflictWhenUserIsAdmin() {
        // Arrange
        when(userRepository.findById(1L)).thenReturn(Optional.of(user(1L, Role.ADMIN)));
        var request = new DriverRequest(1L, "Admin", "12345678901");

        // Act + Assert
        assertThatThrownBy(() -> driverService.create(request))
                .isInstanceOf(ConflictException.class)
                .hasMessage(DriverService.USER_IS_NOT_DRIVER);
        verify(driverRepository, never()).saveAndFlush(any());
    }

    @Test
    void shouldThrowConflictWhenUserAlreadyHasDriverProfile() {
        // Arrange
        when(userRepository.findById(4L)).thenReturn(Optional.of(user(4L, Role.DRIVER)));
        when(driverRepository.existsByUserId(4L)).thenReturn(true);
        var request = new DriverRequest(4L, "Ana", "12345678901");

        // Act + Assert
        assertThatThrownBy(() -> driverService.create(request))
                .isInstanceOf(ConflictException.class)
                .hasMessage(DriverService.USER_ALREADY_LINKED);
    }

    @Test
    void shouldThrowConflictWhenLicenseIsTaken() {
        // Arrange
        when(userRepository.findById(4L)).thenReturn(Optional.of(user(4L, Role.DRIVER)));
        when(driverRepository.existsByLicenseNumber("12345678901")).thenReturn(true);
        var request = new DriverRequest(4L, "Ana", "12345678901");

        // Act + Assert
        assertThatThrownBy(() -> driverService.create(request))
                .isInstanceOf(ConflictException.class)
                .hasMessage(DriverService.LICENSE_ALREADY_REGISTERED);
    }

    @Test
    void shouldMapEachUniqueConstraintToItsConflictMessage() {
        // Arrange
        when(userRepository.findById(4L)).thenReturn(Optional.of(user(4L, Role.DRIVER)));
        when(driverRepository.saveAndFlush(any()))
                .thenThrow(violation(DriverService.LICENSE_UNIQUE_CONSTRAINT))
                .thenThrow(violation(DriverService.USER_UNIQUE_CONSTRAINT));
        var request = new DriverRequest(4L, "Ana", "12345678901");

        // Act + Assert
        assertThatThrownBy(() -> driverService.create(request)).hasMessage(DriverService.LICENSE_ALREADY_REGISTERED);
        assertThatThrownBy(() -> driverService.create(request)).hasMessage(DriverService.USER_ALREADY_LINKED);
    }

    @Test
    void shouldRethrowOtherIntegrityViolations() {
        // Arrange
        var other = violation("fk_drivers_user");
        when(userRepository.findById(4L)).thenReturn(Optional.of(user(4L, Role.DRIVER)));
        when(driverRepository.saveAndFlush(any())).thenThrow(other);
        var request = new DriverRequest(4L, "Ana", "12345678901");

        // Act + Assert
        assertThatThrownBy(() -> driverService.create(request)).isSameAs(other);
    }

    @Test
    void shouldFindOwnDriverProfileOrThrowNotFound() {
        // Arrange
        when(driverRepository.findByUserId(4L)).thenReturn(Optional.of(driver(9L, 4L)));
        when(driverRepository.findByUserId(5L)).thenReturn(Optional.empty());

        // Act
        var own = driverService.findByUserId(4L);

        // Assert
        assertThat(own.id()).isEqualTo(9L);
        assertThatThrownBy(() -> driverService.findByUserId(5L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage(DriverService.NO_DRIVER_PROFILE);
    }

    @Test
    void shouldThrowNotFoundWhenDriverDoesNotExist() {
        // Arrange
        when(driverRepository.findById(99L)).thenReturn(Optional.empty());

        // Act + Assert
        assertThatThrownBy(() -> driverService.findById(99L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Motorista com id 99 não encontrado(a).");
    }

    @Test
    void shouldListAllWhenActiveFilterIsAbsentAndFilterWhenPresent() {
        // Arrange
        var pageable = PageRequest.of(0, 10, Sort.by("id"));
        when(driverRepository.findAll(any(Pageable.class))).thenReturn(new PageImpl<>(List.of(driver(9L, 4L))));
        when(driverRepository.findByActive(anyBoolean(), any())).thenReturn(new PageImpl<>(List.of()));

        // Act
        var all = driverService.list(0, 10, null);
        var active = driverService.list(0, 10, true);

        // Assert
        assertThat(all.getContent()).extracting(DriverResponse::id).containsExactly(9L);
        assertThat(active.getContent()).isEmpty();
        verify(driverRepository).findAll(pageable);
        verify(driverRepository).findByActive(true, pageable);
    }

    @Test
    void shouldUpdateNameAndLicenseKeepingUser() {
        // Arrange
        var driver = driver(9L, 4L);
        when(driverRepository.findById(9L)).thenReturn(Optional.of(driver));
        when(driverRepository.saveAndFlush(driver)).thenReturn(driver);
        var request = new DriverUpdateRequest("Ana Lima", "98765432100");

        // Act
        var response = driverService.update(9L, request);

        // Assert
        assertThat(response.name()).isEqualTo("Ana Lima");
        assertThat(response.licenseNumber()).isEqualTo("98765432100");
        assertThat(response.userId()).isEqualTo(4L);
        assertThat(response.updatedAt()).isEqualTo(NOW);
        verify(driverRepository).existsByLicenseNumberAndIdNot("98765432100", 9L);
    }

    @Test
    void shouldThrowConflictWhenUpdatingToLicenseOfAnotherDriver() {
        // Arrange
        var driver = driver(9L, 4L);
        when(driverRepository.findById(9L)).thenReturn(Optional.of(driver));
        when(driverRepository.existsByLicenseNumberAndIdNot("98765432100", 9L)).thenReturn(true);
        var request = new DriverUpdateRequest("Ana", "98765432100");

        // Act + Assert
        assertThatThrownBy(() -> driverService.update(9L, request)).isInstanceOf(ConflictException.class);
        assertThat(driver.getLicenseNumber()).isEqualTo("12345678901");
    }

    @Test
    void shouldDeactivateAndActivateIdempotently() {
        // Arrange
        var driver = driver(9L, 4L);
        when(driverRepository.findById(9L)).thenReturn(Optional.of(driver));

        // Act
        driverService.deactivate(9L);
        driverService.deactivate(9L);
        var afterDeactivate = driver.isActive();
        var activated = driverService.activate(9L);
        var activatedAgain = driverService.activate(9L);

        // Assert
        assertThat(afterDeactivate).isFalse();
        assertThat(activated.active()).isTrue();
        assertThat(activatedAgain.updatedAt()).isEqualTo(NOW);
    }

    private static User user(Long id, Role role) {
        var user = new User("Usuário " + id, "user" + id + "@atlasroute.com", "hash", role, CREATED);
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    private static Driver driver(Long id, Long userId) {
        return withId(new Driver(user(userId, Role.DRIVER), "Ana", "12345678901", CREATED), id);
    }

    private static Driver withId(Driver driver, Long id) {
        ReflectionTestUtils.setField(driver, "id", id);
        return driver;
    }

    private static DataIntegrityViolationException violation(String constraint) {
        var cause = new ConstraintViolationException("violation", new SQLException("violation"), constraint);
        return new DataIntegrityViolationException("violation", cause);
    }
}
