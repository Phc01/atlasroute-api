package com.atlasroute.api.vehicle;

import java.math.BigDecimal;
import java.time.Instant;

public record VehicleResponse(
        Long id,
        String plate,
        BigDecimal weightCapacityKg,
        BigDecimal volumeCapacityM3,
        boolean active,
        Instant createdAt,
        Instant updatedAt
) {

    public static VehicleResponse from(Vehicle vehicle) {
        return new VehicleResponse(vehicle.getId(), vehicle.getPlate(), vehicle.getWeightCapacityKg(),
                vehicle.getVolumeCapacityM3(), vehicle.isActive(), vehicle.getCreatedAt(), vehicle.getUpdatedAt());
    }
}
