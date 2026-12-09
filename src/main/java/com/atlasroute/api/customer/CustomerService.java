package com.atlasroute.api.customer;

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
public class CustomerService {

    static final String RESOURCE = "Cliente";

    private final CustomerRepository customerRepository;
    private final Clock clock;

    public CustomerService(CustomerRepository customerRepository, Clock clock) {
        this.customerRepository = customerRepository;
        this.clock = clock;
    }

    @Transactional
    public CustomerResponse create(CustomerRequest request) {
        Customer customer = new Customer(request.name(), request.address(), request.latitude(), request.longitude(),
                Instant.now(clock));
        return CustomerResponse.from(customerRepository.saveAndFlush(customer));
    }

    public CustomerResponse findById(Long id) {
        return CustomerResponse.from(load(id));
    }

    public Page<CustomerResponse> list(int page, int size, Boolean active) {
        PageRequest pageable = PageRequest.of(page, size, Sort.by("id"));
        Page<Customer> customers = active == null
                ? customerRepository.findAll(pageable)
                : customerRepository.findByActive(active, pageable);
        return customers.map(CustomerResponse::from);
    }

    @Transactional
    public CustomerResponse update(Long id, CustomerRequest request) {
        Customer customer = load(id);
        customer.update(request.name(), request.address(), request.latitude(), request.longitude(),
                Instant.now(clock));
        return CustomerResponse.from(customerRepository.saveAndFlush(customer));
    }

    @Transactional
    public void deactivate(Long id) {
        load(id).deactivate(Instant.now(clock));
    }

    @Transactional
    public CustomerResponse activate(Long id) {
        Customer customer = load(id);
        customer.activate(Instant.now(clock));
        return CustomerResponse.from(customer);
    }

    private Customer load(Long id) {
        return customerRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException(RESOURCE, id));
    }
}
