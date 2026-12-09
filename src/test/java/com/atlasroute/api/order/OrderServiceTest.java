package com.atlasroute.api.order;

import com.atlasroute.api.customer.Customer;
import com.atlasroute.api.customer.CustomerRepository;
import com.atlasroute.api.error.ConflictException;
import com.atlasroute.api.error.ResourceNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OrderServiceTest {

    private static final Instant CREATED = Instant.parse("2026-12-01T10:00:00Z");
    private static final Instant NOW = Instant.parse("2026-12-09T12:00:00Z");

    private OrderRepository orderRepository;
    private CustomerRepository customerRepository;
    private OrderService orderService;

    @BeforeEach
    void setUp() {
        orderRepository = mock(OrderRepository.class);
        customerRepository = mock(CustomerRepository.class);
        orderService = new OrderService(orderRepository, customerRepository, Clock.fixed(NOW, ZoneOffset.UTC));
        when(orderRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(orderRepository.findByIdForUpdate(any()))
                .thenAnswer(invocation -> orderRepository.findById(invocation.getArgument(0)));
    }

    @Test
    void shouldCreatePendingOrderForActiveCustomer() {
        // Arrange
        var customer = customer(4L, true);
        when(customerRepository.findById(4L)).thenReturn(Optional.of(customer));
        when(orderRepository.saveAndFlush(any())).thenAnswer(invocation -> withId(invocation.getArgument(0), 9L));

        // Act
        var response = orderService.create(request(4L, "Frágil"));

        // Assert
        assertThat(response.id()).isEqualTo(9L);
        assertThat(response.customerId()).isEqualTo(4L);
        assertThat(response.customerName()).isEqualTo("Mercado");
        assertThat(response.status()).isEqualTo(OrderStatus.PENDING);
        assertThat(response.weightKg()).hasToString("150.50");
        assertThat(response.notes()).isEqualTo("Frágil");
        assertThat(response.createdAt()).isEqualTo(NOW);
    }

    @Test
    void shouldReturn404ForUnknownCustomerAnd409ForInactiveCustomer() {
        // Arrange
        when(customerRepository.findById(4L)).thenReturn(Optional.empty());
        when(customerRepository.findById(5L)).thenReturn(Optional.of(customer(5L, false)));

        // Act + Assert
        assertThatThrownBy(() -> orderService.create(request(4L, null)))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Cliente com id 4 não encontrado(a).");
        assertThatThrownBy(() -> orderService.create(request(5L, null)))
                .isInstanceOf(ConflictException.class)
                .hasMessage(OrderService.CUSTOMER_INACTIVE);
        verify(orderRepository, never()).saveAndFlush(any());
    }

    @Test
    void shouldPickRepositoryMethodByFilters() {
        // Arrange
        var pageable = PageRequest.of(0, 20, Sort.by("id"));
        var empty = new PageImpl<Order>(List.of());
        when(orderRepository.findAll(pageable)).thenReturn(empty);
        when(orderRepository.findByStatus(OrderStatus.PENDING, pageable)).thenReturn(empty);
        when(orderRepository.findByCustomerId(4L, pageable)).thenReturn(empty);
        when(orderRepository.findByStatusAndCustomerId(OrderStatus.CANCELED, 4L, pageable)).thenReturn(empty);

        // Act
        orderService.list(0, 20, null, null);
        orderService.list(0, 20, OrderStatus.PENDING, null);
        orderService.list(0, 20, null, 4L);
        orderService.list(0, 20, OrderStatus.CANCELED, 4L);

        // Assert
        verify(orderRepository).findAll(pageable);
        verify(orderRepository).findByStatus(OrderStatus.PENDING, pageable);
        verify(orderRepository).findByCustomerId(4L, pageable);
        verify(orderRepository).findByStatusAndCustomerId(OrderStatus.CANCELED, 4L, pageable);
    }

    @Test
    void shouldUpdatePendingOrderKeepingCustomerThatBecameInactive() {
        // Arrange: o cliente ficou inativo depois do pedido; corrigir peso não exige reativá-lo
        var customer = customer(4L, true);
        var order = existing(9L, customer);
        customer.deactivate(NOW);
        when(orderRepository.findById(9L)).thenReturn(Optional.of(order));

        // Act
        var response = orderService.update(9L, request(4L, "Novo"));

        // Assert
        assertThat(response.notes()).isEqualTo("Novo");
        assertThat(response.updatedAt()).isEqualTo(NOW);
        verify(customerRepository, never()).findById(any());
    }

    @Test
    void shouldRejectMovingOrderToInactiveCustomer() {
        // Arrange
        var order = existing(9L, customer(4L, true));
        when(orderRepository.findById(9L)).thenReturn(Optional.of(order));
        when(customerRepository.findById(5L)).thenReturn(Optional.of(customer(5L, false)));

        // Act + Assert
        assertThatThrownBy(() -> orderService.update(9L, request(5L, null)))
                .isInstanceOf(ConflictException.class)
                .hasMessage(OrderService.CUSTOMER_INACTIVE);
        assertThat(order.getCustomer().getId()).isEqualTo(4L);
    }

    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = {"ASSIGNED", "DELIVERED", "CANCELED"})
    void shouldReturn409WhenUpdatingOrderThatIsNotPending(OrderStatus status) {
        // Arrange
        var order = existing(9L, customer(4L, true));
        ReflectionTestUtils.setField(order, "status", status);
        when(orderRepository.findById(9L)).thenReturn(Optional.of(order));

        // Act + Assert
        assertThatThrownBy(() -> orderService.update(9L, request(4L, null)))
                .isInstanceOf(ConflictException.class)
                .hasMessage(OrderService.ONLY_PENDING_CAN_CHANGE);
    }

    @Test
    void shouldCancelPendingAndKeepCancelledOrderAsIs() {
        // Arrange
        var pending = existing(9L, customer(4L, true));
        var cancelled = existing(10L, customer(4L, true));
        cancelled.cancel(CREATED);
        when(orderRepository.findById(9L)).thenReturn(Optional.of(pending));
        when(orderRepository.findById(10L)).thenReturn(Optional.of(cancelled));

        // Act
        var first = orderService.cancel(9L);
        var again = orderService.cancel(10L);

        // Assert
        assertThat(first.status()).isEqualTo(OrderStatus.CANCELED);
        assertThat(first.updatedAt()).isEqualTo(NOW);
        assertThat(again.updatedAt()).isEqualTo(CREATED);
    }

    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = {"ASSIGNED", "DELIVERED"})
    void shouldReturn409WhenCancellingOrderInRouteOrDelivered(OrderStatus status) {
        // Arrange
        var order = existing(9L, customer(4L, true));
        ReflectionTestUtils.setField(order, "status", status);
        when(orderRepository.findById(9L)).thenReturn(Optional.of(order));

        // Act + Assert
        assertThatThrownBy(() -> orderService.cancel(9L))
                .isInstanceOf(ConflictException.class)
                .hasMessage(OrderService.ONLY_PENDING_CAN_CANCEL);
    }

    @Test
    void shouldReturn404ForUnknownOrder() {
        // Arrange
        when(orderRepository.findById(99L)).thenReturn(Optional.empty());

        // Act + Assert
        assertThatThrownBy(() -> orderService.findById(99L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Pedido com id 99 não encontrado(a).");
        assertThatThrownBy(() -> orderService.cancel(99L)).isInstanceOf(ResourceNotFoundException.class);
    }

    private static OrderRequest request(Long customerId, String notes) {
        return new OrderRequest(customerId, new BigDecimal("150.5"), new BigDecimal("2"), notes);
    }

    private static Customer customer(Long id, boolean active) {
        var customer = new Customer("Mercado", "Rua A", BigDecimal.ZERO, BigDecimal.ZERO, CREATED);
        ReflectionTestUtils.setField(customer, "id", id);
        if (!active) {
            customer.deactivate(CREATED);
        }
        return customer;
    }

    private static Order existing(Long id, Customer customer) {
        return withId(new Order(customer, BigDecimal.TEN, BigDecimal.ONE, null, CREATED), id);
    }

    private static Order withId(Order order, Long id) {
        ReflectionTestUtils.setField(order, "id", id);
        return order;
    }
}
