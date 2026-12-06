package com.atlasroute.api.driver;

import java.time.Instant;

public record DriverResponse(
        Long id,
        Long userId,
        String email,
        String name,
        String licenseNumber,
        boolean active,
        Instant createdAt,
        Instant updatedAt
) {

    public static DriverResponse from(Driver driver) {
        return new DriverResponse(driver.getId(), driver.getUser().getId(), driver.getUser().getEmail(),
                driver.getName(), driver.getLicenseNumber(), driver.isActive(), driver.getCreatedAt(),
                driver.getUpdatedAt());
    }

    @Override
    public String toString() {
        return "DriverResponse[id=" + id + ", userId=" + userId + ", email=" + email + ", name=" + name
                + ", licenseNumber=***, active=" + active + ", createdAt=" + createdAt
                + ", updatedAt=" + updatedAt + "]";
    }
}
