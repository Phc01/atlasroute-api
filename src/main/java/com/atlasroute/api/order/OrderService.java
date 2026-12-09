package com.atlasroute.api.order;

import com.atlasroute.api.customer.Customer;
import com.atlasroute.api.customer.CustomerRepository;
import com.atlasroute.api.error.ConflictException;
import com.atlasroute.api.error.ResourceNotFoundException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;

@Service
@Transactional(readOnly = true)
public class OrderService {

    static final String RESOURCE = "Pedido";
    static final String CUSTOMER_RESOURCE = "Cliente";
    static final String CUSTOMER_INACTIVE = "Cliente inativo não pode receber pedido.";
    static final String ONLY_PENDING_CAN_CHANGE = "Só pedido pendente pode ser alterado.";
    static final String ONLY_PENDING_CAN_CANCEL = "Só pedido pendente pode ser cancelado.";

    private final OrderRepository orderRepository;
    private final CustomerRepository customerRepository;
    private final Clock clock;

    public OrderService(OrderRepository orderRepository, CustomerRepository customerRepository, Clock clock) {
        this.orderRepository = orderRepository;
        this.customerRepository = customerRepository;
        this.clock = clock;
    }

    @Transactional
    public OrderResponse create(OrderRequest request) {
        Customer customer = activeCustomer(request.customerId());
        Order order = new Order(customer, request.weightKg(), request.volumeM3(), request.notes(), Instant.now(clock));
        return OrderResponse.from(orderRepository.saveAndFlush(order));
    }

    public OrderResponse findById(Long id) {
        return OrderResponse.from(load(id));
    }

    public Page<OrderResponse> list(int page, int size, OrderStatus status, Long customerId) {
        PageRequest pageable = PageRequest.of(page, size, Sort.by("id"));
        Page<Order> orders;
        if (status != null && customerId != null) {
            orders = orderRepository.findByStatusAndCustomerId(status, customerId, pageable);
        } else if (status != null) {
            orders = orderRepository.findByStatus(status, pageable);
        } else if (customerId != null) {
            orders = orderRepository.findByCustomerId(customerId, pageable);
        } else {
            orders = orderRepository.findAll(pageable);
        }
        return orders.map(OrderResponse::from);
    }

    @Transactional
    public OrderResponse update(Long id, OrderRequest request) {
        Order order = loadForUpdate(id);
        if (!order.isPending()) {
            throw new ConflictException(ONLY_PENDING_CAN_CHANGE);
        }
        Customer customer = order.getCustomer().getId().equals(request.customerId())
                ? order.getCustomer()
                : activeCustomer(request.customerId());
        order.update(customer, request.weightKg(), request.volumeM3(), request.notes(), Instant.now(clock));
        return OrderResponse.from(orderRepository.saveAndFlush(order));
    }

    @Transactional
    public OrderResponse cancel(Long id) {
        Order order = loadForUpdate(id);
        if (order.getStatus() != OrderStatus.CANCELED && !order.isPending()) {
            throw new ConflictException(ONLY_PENDING_CAN_CANCEL);
        }
        order.cancel(Instant.now(clock));
        return OrderResponse.from(orderRepository.saveAndFlush(order));
    }

    private Customer activeCustomer(Long customerId) {
        Customer customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new ResourceNotFoundException(CUSTOMER_RESOURCE, customerId));
        if (!customer.isActive()) {
            throw new ConflictException(CUSTOMER_INACTIVE);
        }
        return customer;
    }

    private Order load(Long id) {
        return orderRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException(RESOURCE, id));
    }

    private Order loadForUpdate(Long id) {
        return orderRepository.findByIdForUpdate(id).orElseThrow(() -> new ResourceNotFoundException(RESOURCE, id));
    }
}
