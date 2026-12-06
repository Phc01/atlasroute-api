package com.atlasroute.api.vehicle;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.math.BigDecimal;

public record VehicleRequest(
        @NotNull(message = "é obrigatória")
        @Pattern(regexp = Vehicle.PLATE_PATTERN, message = "deve estar no formato ABC1234 ou ABC1D23")
        String plate,

        @NotNull(message = "é obrigatória")
        @DecimalMin(value = "0", inclusive = false, message = "deve ser maior que 0")
        @Digits(integer = 8, fraction = 2, message = "deve ter no máximo 8 dígitos inteiros e 2 casas decimais")
        BigDecimal weightCapacityKg,

        @NotNull(message = "é obrigatória")
        @DecimalMin(value = "0", inclusive = false, message = "deve ser maior que 0")
        @Digits(integer = 5, fraction = 3, message = "deve ter no máximo 5 dígitos inteiros e 3 casas decimais")
        BigDecimal volumeCapacityM3
) {

    public VehicleRequest {
        plate = plate == null ? null : Vehicle.normalizePlate(plate);
    }
}
