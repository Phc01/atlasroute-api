package com.atlasroute.api.customer;

import java.math.BigDecimal;
import java.time.Instant;

public record CustomerResponse(
        Long id,
        String name,
        String address,
        BigDecimal latitude,
        BigDecimal longitude,
        boolean active,
        Instant createdAt,
        Instant updatedAt
) {

    public static CustomerResponse from(Customer customer) {
        return new CustomerResponse(customer.getId(), customer.getName(), customer.getAddress(),
                customer.getLatitude(), customer.getLongitude(), customer.isActive(), customer.getCreatedAt(),
                customer.getUpdatedAt());
    }
}
