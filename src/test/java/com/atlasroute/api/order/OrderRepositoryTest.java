package com.atlasroute.api.order;

import com.atlasroute.api.TestcontainersConfiguration;
import com.atlasroute.api.customer.Customer;
import com.atlasroute.api.customer.CustomerRepository;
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
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
class OrderRepositoryTest {

    private static final Instant NOW = Instant.parse("2026-12-09T12:00:00Z");
    private static final String INSERT = "INSERT INTO orders (customer_id, weight_kg, volume_m3, status, notes, "
            + "created_at, updated_at) VALUES (?, ?, ?, ?, ?, now(), now())";

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private TestEntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void cleanUp() {
        orderRepository.deleteAllInBatch();
    }

    @Test
    void shouldSaveOrderAndLoadCustomerWithoutExtraQuery() {
        // Arrange
        var customer = customer("Mercado");
        var order = new Order(customer, new BigDecimal("150.5"), new BigDecimal("2.25"), "Frágil", NOW);

        // Act
        var saved = orderRepository.saveAndFlush(order);
        entityManager.clear();
        var found = orderRepository.findById(saved.getId()).orElseThrow();
        entityManager.detach(found);

        // Assert: o EntityGraph trouxe o cliente junto, então ler o nome fora da sessão funciona
        assertThat(found.getCustomer().getName()).isEqualTo("Mercado");
        assertThat(found.getWeightKg()).isEqualByComparingTo("150.50");
        assertThat(found.getVolumeM3()).isEqualByComparingTo("2.250");
        assertThat(found.getStatus()).isEqualTo(OrderStatus.PENDING);
        assertThat(found.getNotes()).isEqualTo("Frágil");
    }

    @Test
    void shouldFilterByStatusAndCustomerOrderedById() {
        // Arrange
        var mercado = customer("Mercado");
        var padaria = customer("Padaria");
        var first = orderRepository.saveAndFlush(order(mercado));
        var cancelled = order(mercado);
        cancelled.cancel(NOW);
        orderRepository.saveAndFlush(cancelled);
        var other = orderRepository.saveAndFlush(order(padaria));
        var pageable = PageRequest.of(0, 10, Sort.by("id"));

        // Act
        var pending = orderRepository.findByStatus(OrderStatus.PENDING, pageable);
        var ofMercado = orderRepository.findByCustomerId(mercado.getId(), pageable);
        var pendingOfMercado = orderRepository.findByStatusAndCustomerId(OrderStatus.PENDING, mercado.getId(), pageable);

        // Assert
        assertThat(pending.getContent()).extracting(Order::getId).containsExactly(first.getId(), other.getId());
        assertThat(ofMercado.getContent()).extracting(Order::getId).containsExactly(first.getId(), cancelled.getId());
        assertThat(pendingOfMercado.getContent()).extracting(Order::getId).containsExactly(first.getId());
    }

    @Test
    void shouldIncrementVersionOnEachChange() {
        // Arrange
        var order = orderRepository.saveAndFlush(order(customer("Mercado")));
        var initial = (long) ReflectionTestUtils.getField(order, "version");

        // Act
        order.cancel(NOW);
        orderRepository.saveAndFlush(order);

        // Assert
        assertThat(ReflectionTestUtils.getField(order, "version")).isEqualTo(initial + 1);
    }

    @ParameterizedTest
    @CsvSource(nullValues = "NULL", value = {
            "0, 1, PENDING, NULL, ck_orders_weight_positive",
            "1, -0.001, PENDING, NULL, ck_orders_volume_positive",
            "1, 1, SHIPPED, NULL, ck_orders_status",
            "1, 1, pending, NULL, ck_orders_status",
            "1, 1, PENDING, '   ', ck_orders_notes_not_blank"})
    void shouldRejectInvalidRowsInsertedOutsideTheApplication(String weight, String volume, String status, String notes,
                                                              String constraint) {
        // Arrange
        var customerId = customer("Mercado").getId();

        // Act + Assert
        assertThatThrownBy(() -> jdbcTemplate.update(INSERT, customerId, new BigDecimal(weight), new BigDecimal(volume),
                status, notes))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining(constraint);
    }

    @Test
    void shouldRejectUnknownCustomer() {
        // Arrange
        var unknownCustomer = Long.MAX_VALUE;

        // Act + Assert
        assertThatThrownBy(() -> jdbcTemplate.update(INSERT, unknownCustomer, BigDecimal.ONE, BigDecimal.ONE, "PENDING",
                null))
                .hasMessageContaining("fk_orders_customer");
    }

    private Customer customer(String name) {
        return customerRepository.saveAndFlush(new Customer(name, "Rua A", BigDecimal.ZERO, BigDecimal.ZERO, NOW));
    }

    private static Order order(Customer customer) {
        return new Order(customer, BigDecimal.TEN, BigDecimal.ONE, null, NOW);
    }
}
