package com.atlasroute.api.driver;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record DriverUpdateRequest(
        @NotBlank(message = "é obrigatório")
        @Size(max = 120, message = "deve ter no máximo 120 caracteres")
        String name,

        @NotNull(message = "é obrigatória")
        @Pattern(regexp = Driver.LICENSE_NUMBER_PATTERN, message = "deve ter 11 dígitos, só números")
        String licenseNumber
) {

    public DriverUpdateRequest {
        name = name == null ? null : name.strip();
        licenseNumber = licenseNumber == null ? null : licenseNumber.strip();
    }

    @Override
    public String toString() {
        return "DriverUpdateRequest[name=" + name + ", licenseNumber=***]";
    }
}
