package com.atlasroute.api.customer;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record CustomerRequest(
        @NotBlank(message = "é obrigatório")
        @Size(max = 120, message = "deve ter no máximo 120 caracteres")
        String name,

        @NotBlank(message = "é obrigatório")
        @Size(max = 255, message = "deve ter no máximo 255 caracteres")
        String address,

        @NotNull(message = "é obrigatória")
        @DecimalMin(value = "-90", message = "deve estar entre -90 e 90")
        @DecimalMax(value = "90", message = "deve estar entre -90 e 90")
        @Digits(integer = 10, fraction = Customer.COORDINATE_SCALE, message = "deve ter no máximo 6 casas decimais")
        BigDecimal latitude,

        @NotNull(message = "é obrigatória")
        @DecimalMin(value = "-180", message = "deve estar entre -180 e 180")
        @DecimalMax(value = "180", message = "deve estar entre -180 e 180")
        @Digits(integer = 10, fraction = Customer.COORDINATE_SCALE, message = "deve ter no máximo 6 casas decimais")
        BigDecimal longitude
) {

    public CustomerRequest {
        name = name == null ? null : name.strip();
        address = address == null ? null : address.strip();
    }
}
