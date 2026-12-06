package com.atlasroute.api.driver;

import com.atlasroute.api.TestcontainersConfiguration;
import com.atlasroute.api.error.ConstraintViolations;
import com.atlasroute.api.user.Role;
import com.atlasroute.api.user.User;
import com.atlasroute.api.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
class DriverRepositoryTest {

    private static final Instant NOW = Instant.parse("2026-12-06T12:00:00Z");
    private static final String INSERT_DRIVER = "INSERT INTO drivers (user_id, name, license_number, created_at, "
            + "updated_at) VALUES (?, ?, '12345678901', now(), now())";

    @Autowired
    private DriverRepository driverRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TestEntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldSaveDriverLinkedToUserAndFindByUserId() {
        // Arrange
        var user = user("ana@atlasroute.com");
        var driver = new Driver(user, " Ana Souza ", "12345678901", NOW);

        // Act
        driverRepository.saveAndFlush(driver);
        entityManager.clear();
        var found = driverRepository.findByUserId(user.getId());

        // Assert
        assertThat(found).isPresent();
        assertThat(found.get().getName()).isEqualTo("Ana Souza");
        assertThat(found.get().getLicenseNumber()).isEqualTo("12345678901");
        assertThat(found.get().getUser().getEmail()).isEqualTo("ana@atlasroute.com");
        assertThat(found.get().isActive()).isTrue();
        assertThat(found.get().getCreatedAt()).isEqualTo(NOW);
    }

    @Test
    void shouldTellWhetherLicenseOrUserIsTaken() {
        // Arrange
        var user = user("ana@atlasroute.com");
        var saved = driverRepository.saveAndFlush(new Driver(user, "Ana", "12345678901", NOW));

        // Act
        var licenseTaken = driverRepository.existsByLicenseNumber("12345678901");
        var licenseTakenByOther = driverRepository.existsByLicenseNumberAndIdNot("12345678901", saved.getId());
        var userTaken = driverRepository.existsByUserId(user.getId());

        // Assert
        assertThat(licenseTaken).isTrue();
        assertThat(licenseTakenByOther).isFalse();
        assertThat(userTaken).isTrue();
    }

    @Test
    void shouldFilterByActiveOrderedById() {
        // Arrange
        var first = driverRepository.saveAndFlush(new Driver(user("a@atlasroute.com"), "A", "11111111111", NOW));
        var inactive = new Driver(user("b@atlasroute.com"), "B", "22222222222", NOW);
        inactive.deactivate(NOW);
        driverRepository.saveAndFlush(inactive);

        // Act
        var page = driverRepository.findByActive(true, PageRequest.of(0, 10, Sort.by("id")));

        // Assert
        assertThat(page.getContent()).extracting(Driver::getId).containsExactly(first.getId());
    }

    @Test
    void shouldRejectSecondDriverForSameUserWithNamedConstraint() {
        // Arrange
        var user = user("ana@atlasroute.com");
        driverRepository.saveAndFlush(new Driver(user, "Ana", "12345678901", NOW));
        var duplicate = new Driver(user, "Ana de novo", "98765432100", NOW);

        // Act + Assert
        assertThatThrownBy(() -> driverRepository.saveAndFlush(duplicate))
                .isInstanceOfSatisfying(DataIntegrityViolationException.class, ex ->
                        assertThat(ConstraintViolations.constraintName(ex))
                                .hasValueSatisfying(name -> assertThat(name)
                                        .isEqualToIgnoringCase(DriverService.USER_UNIQUE_CONSTRAINT)));
    }

    @Test
    void shouldRejectDuplicateLicenseWithNamedConstraint() {
        // Arrange
        driverRepository.saveAndFlush(new Driver(user("a@atlasroute.com"), "A", "12345678901", NOW));
        var duplicate = new Driver(user("b@atlasroute.com"), "B", "12345678901", NOW);

        // Act + Assert
        assertThatThrownBy(() -> driverRepository.saveAndFlush(duplicate))
                .isInstanceOfSatisfying(DataIntegrityViolationException.class, ex ->
                        assertThat(ConstraintViolations.isViolationOf(ex, DriverService.LICENSE_UNIQUE_CONSTRAINT))
                                .isTrue());
    }

    @ParameterizedTest
    @ValueSource(strings = {"1234567890", "123456789012", "1234567890a", " 2345678901", "１2345678901"})
    void shouldRejectLicenseOutsideFormatInsertedOutsideTheApplication(String license) {
        // Arrange
        var user = user("ana@atlasroute.com");
        var sql = "INSERT INTO drivers (user_id, name, license_number, created_at, updated_at) "
                + "VALUES (?, 'Ana', ?, now(), now())";

        // Act + Assert
        assertThatThrownBy(() -> jdbcTemplate.update(sql, user.getId(), license))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void shouldRejectBlankName() {
        // Arrange
        var user = user("ana@atlasroute.com");

        // Act + Assert
        assertThatThrownBy(() -> jdbcTemplate.update(INSERT_DRIVER, user.getId(), "   "))
                .hasMessageContaining("ck_drivers_name_not_blank");
    }

    @Test
    void shouldRejectUnknownUser() {
        // Arrange
        var unknownUserId = Long.MAX_VALUE;

        // Act + Assert
        assertThatThrownBy(() -> jdbcTemplate.update(INSERT_DRIVER, unknownUserId, "Ana"))
                .hasMessageContaining("fk_drivers_user");
    }

    private User user(String email) {
        return userRepository.saveAndFlush(new User("Motorista", email, "hash", Role.DRIVER, NOW));
    }
}
