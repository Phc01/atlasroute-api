package com.atlasroute.api.customer;

import com.atlasroute.api.error.ResourceNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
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

class CustomerServiceTest {

    private static final Instant CREATED = Instant.parse("2026-12-01T10:00:00Z");
    private static final Instant NOW = Instant.parse("2026-12-08T12:00:00Z");

    private CustomerRepository customerRepository;
    private CustomerService customerService;

    @BeforeEach
    void setUp() {
        customerRepository = mock(CustomerRepository.class);
        customerService = new CustomerService(customerRepository, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void shouldCreateActiveCustomer() {
        // Arrange
        when(customerRepository.saveAndFlush(any())).thenAnswer(invocation -> withId(invocation.getArgument(0), 5L));
        var request = request("Mercado Central", "-23.550520", "-46.633308");

        // Act
        var response = customerService.create(request);

        // Assert
        assertThat(response.id()).isEqualTo(5L);
        assertThat(response.name()).isEqualTo("Mercado Central");
        assertThat(response.latitude()).isEqualByComparingTo("-23.550520");
        assertThat(response.longitude()).isEqualByComparingTo("-46.633308");
        assertThat(response.active()).isTrue();
        assertThat(response.createdAt()).isEqualTo(NOW);
        assertThat(response.updatedAt()).isEqualTo(NOW);
    }

    @Test
    void shouldThrowNotFoundWhenCustomerDoesNotExist() {
        // Arrange
        when(customerRepository.findById(99L)).thenReturn(Optional.empty());

        // Act + Assert
        assertThatThrownBy(() -> customerService.findById(99L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Cliente com id 99 não encontrado(a).");
    }

    @Test
    void shouldListAllWhenActiveFilterIsAbsentAndFilterWhenPresent() {
        // Arrange
        var pageable = PageRequest.of(1, 5, Sort.by("id"));
        when(customerRepository.findAll(any(Pageable.class))).thenReturn(new PageImpl<>(List.of(existing(1L))));
        when(customerRepository.findByActive(anyBoolean(), any())).thenReturn(new PageImpl<>(List.of()));

        // Act
        var all = customerService.list(1, 5, null);
        var inactive = customerService.list(1, 5, false);

        // Assert
        assertThat(all.getContent()).extracting(CustomerResponse::id).containsExactly(1L);
        assertThat(inactive.getContent()).isEmpty();
        verify(customerRepository).findAll(pageable);
        verify(customerRepository).findByActive(false, pageable);
    }

    @Test
    void shouldUpdateEveryField() {
        // Arrange
        var customer = existing(3L);
        when(customerRepository.findById(3L)).thenReturn(Optional.of(customer));
        when(customerRepository.saveAndFlush(customer)).thenReturn(customer);
        var request = request("Padaria Nova", "-22.906847", "-43.172897");

        // Act
        var response = customerService.update(3L, request);

        // Assert
        assertThat(response.name()).isEqualTo("Padaria Nova");
        assertThat(response.address()).isEqualTo("Rua B, 200");
        assertThat(response.latitude()).isEqualByComparingTo("-22.906847");
        assertThat(response.longitude()).isEqualByComparingTo("-43.172897");
        assertThat(response.createdAt()).isEqualTo(CREATED);
        assertThat(response.updatedAt()).isEqualTo(NOW);
    }

    @Test
    void shouldThrowNotFoundWhenUpdatingMissingCustomer() {
        // Arrange
        when(customerRepository.findById(99L)).thenReturn(Optional.empty());
        var request = request("Padaria", "0", "0");

        // Act + Assert
        assertThatThrownBy(() -> customerService.update(99L, request)).isInstanceOf(ResourceNotFoundException.class);
        verify(customerRepository, never()).saveAndFlush(any());
    }

    @Test
    void shouldDeactivateAndKeepTimestampWhenAlreadyInactive() {
        // Arrange
        var customer = existing(3L);
        when(customerRepository.findById(3L)).thenReturn(Optional.of(customer));

        // Act
        customerService.deactivate(3L);
        customer.deactivate(NOW.plusSeconds(60));

        // Assert
        assertThat(customer.isActive()).isFalse();
        assertThat(customer.getUpdatedAt()).isEqualTo(NOW);
    }

    @Test
    void shouldActivateInactiveCustomerAndKeepTimestampWhenAlreadyActive() {
        // Arrange
        var inactive = existing(3L);
        inactive.deactivate(CREATED);
        var active = existing(4L);
        when(customerRepository.findById(3L)).thenReturn(Optional.of(inactive));
        when(customerRepository.findById(4L)).thenReturn(Optional.of(active));

        // Act
        var reactivated = customerService.activate(3L);
        var unchanged = customerService.activate(4L);

        // Assert
        assertThat(reactivated.active()).isTrue();
        assertThat(reactivated.updatedAt()).isEqualTo(NOW);
        assertThat(unchanged.updatedAt()).isEqualTo(CREATED);
    }

    private static CustomerRequest request(String name, String latitude, String longitude) {
        return new CustomerRequest(name, " Rua B, 200 ", new BigDecimal(latitude), new BigDecimal(longitude));
    }

    private static Customer existing(Long id) {
        return withId(new Customer("Mercado", "Rua A, 100", new BigDecimal("-23.5"), new BigDecimal("-46.6"), CREATED),
                id);
    }

    private static Customer withId(Customer customer, Long id) {
        ReflectionTestUtils.setField(customer, "id", id);
        return customer;
    }
}
