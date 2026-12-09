package com.atlasroute.api.customer;

import com.atlasroute.api.TestcontainersConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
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
class CustomerRepositoryTest {

    private static final Instant NOW = Instant.parse("2026-12-08T12:00:00Z");
    private static final String INSERT = "INSERT INTO customers (name, address, latitude, longitude, created_at, "
            + "updated_at) VALUES (?, ?, ?, ?, now(), now())";

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private TestEntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void cleanUp() {
        jdbcTemplate.update("delete from orders");
        customerRepository.deleteAllInBatch();
    }

    @Test
    void shouldSaveCustomerKeepingCoordinatePrecision() {
        // Arrange
        var customer = new Customer(" Mercado Central ", " Rua A, 100 ", new BigDecimal("-23.550520"),
                new BigDecimal("-46.633308"), NOW);

        // Act
        var saved = customerRepository.saveAndFlush(customer);
        entityManager.clear();
        var found = customerRepository.findById(saved.getId());

        // Assert
        assertThat(found).isPresent();
        assertThat(found.get().getName()).isEqualTo("Mercado Central");
        assertThat(found.get().getAddress()).isEqualTo("Rua A, 100");
        assertThat(found.get().getLatitude()).isEqualByComparingTo("-23.550520");
        assertThat(found.get().getLongitude()).isEqualByComparingTo("-46.633308");
        assertThat(found.get().isActive()).isTrue();
        assertThat(found.get().getCreatedAt()).isEqualTo(NOW);
    }

    @Test
    void shouldAcceptCoordinateLimits() {
        // Arrange
        var north = customer("90", "180");
        var south = customer("-90", "-180");

        // Act
        customerRepository.saveAndFlush(north);
        customerRepository.saveAndFlush(south);

        // Assert
        assertThat(customerRepository.count()).isEqualTo(2);
    }

    @Test
    void shouldFilterByActiveOrderedById() {
        // Arrange
        var first = customerRepository.saveAndFlush(customer("1", "1"));
        var inactive = customer("2", "2");
        inactive.deactivate(NOW);
        customerRepository.saveAndFlush(inactive);
        var third = customerRepository.saveAndFlush(customer("3", "3"));

        // Act
        var page = customerRepository.findByActive(true, PageRequest.of(0, 10, Sort.by("id")));

        // Assert
        assertThat(page.getContent()).extracting(Customer::getId).containsExactly(first.getId(), third.getId());
    }

    @ParameterizedTest
    @CsvSource({"90.000001, 0, ck_customers_latitude_range", "-90.000001, 0, ck_customers_latitude_range",
            "0, 180.000001, ck_customers_longitude_range", "0, -180.000001, ck_customers_longitude_range"})
    void shouldRejectCoordinatesOutOfRangeInsertedOutsideTheApplication(String latitude, String longitude,
                                                                        String constraint) {
        // Arrange
        var lat = new BigDecimal(latitude);
        var lng = new BigDecimal(longitude);

        // Act + Assert
        assertThatThrownBy(() -> jdbcTemplate.update(INSERT, "Cliente", "Rua A", lat, lng))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining(constraint);
    }

    @Test
    void shouldRejectBlankName() {
        // Arrange
        var name = "   ";

        // Act + Assert
        assertThatThrownBy(() -> jdbcTemplate.update(INSERT, name, "Rua A", BigDecimal.ZERO, BigDecimal.ZERO))
                .hasMessageContaining("ck_customers_name_not_blank");
    }

    @Test
    void shouldRejectBlankAddress() {
        // Arrange
        var address = "   ";

        // Act + Assert
        assertThatThrownBy(() -> jdbcTemplate.update(INSERT, "Cliente", address, BigDecimal.ZERO, BigDecimal.ZERO))
                .hasMessageContaining("ck_customers_address_not_blank");
    }

    private static Customer customer(String latitude, String longitude) {
        return new Customer("Cliente", "Rua A, 1", new BigDecimal(latitude), new BigDecimal(longitude), NOW);
    }
}
