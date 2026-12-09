package com.atlasroute.api.order;

import java.math.BigDecimal;
import java.time.Instant;

public record OrderResponse(
        Long id,
        Long customerId,
        String customerName,
        BigDecimal weightKg,
        BigDecimal volumeM3,
        OrderStatus status,
        String notes,
        Instant createdAt,
        Instant updatedAt
) {

    public static OrderResponse from(Order order) {
        return new OrderResponse(order.getId(), order.getCustomer().getId(), order.getCustomer().getName(),
                order.getWeightKg(), order.getVolumeM3(), order.getStatus(), order.getNotes(), order.getCreatedAt(),
                order.getUpdatedAt());
    }
}
