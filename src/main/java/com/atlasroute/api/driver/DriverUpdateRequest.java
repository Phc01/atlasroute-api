package com.atlasroute.api.driver;

import com.atlasroute.api.validation.TextRules;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record DriverUpdateRequest(
        @NotBlank(message = "é obrigatório")
        @Size(max = 120, message = "deve ter no máximo 120 caracteres")
        @Pattern(regexp = TextRules.PRINTABLE_TEXT, message = TextRules.PRINTABLE_TEXT_MESSAGE)
        @Pattern(regexp = TextRules.HAS_LETTER_OR_DIGIT, message = TextRules.HAS_LETTER_OR_DIGIT_MESSAGE)
        String name,

        @NotNull(message = "é obrigatória")
        @Pattern(regexp = Driver.LICENSE_NUMBER_PATTERN, message = "deve ter 11 dígitos, só números")
        String licenseNumber
) {

    public DriverUpdateRequest {
        name = TextRules.normalizeSpaces(name);
        licenseNumber = licenseNumber == null ? null : licenseNumber.strip();
    }

    @Override
    public String toString() {
        return "DriverUpdateRequest[name=" + name + ", licenseNumber=***]";
    }
}
