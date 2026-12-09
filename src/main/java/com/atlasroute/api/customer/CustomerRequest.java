package com.atlasroute.api.customer;

import com.atlasroute.api.validation.TextRules;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record CustomerRequest(
        @NotBlank(message = "é obrigatório")
        @Size(max = 120, message = "deve ter no máximo 120 caracteres")
        @Pattern(regexp = TextRules.PRINTABLE_TEXT, message = TextRules.PRINTABLE_TEXT_MESSAGE)
        @Pattern(regexp = TextRules.HAS_LETTER_OR_DIGIT, message = TextRules.HAS_LETTER_OR_DIGIT_MESSAGE)
        String name,

        @NotBlank(message = "é obrigatório")
        @Size(max = 255, message = "deve ter no máximo 255 caracteres")
        @Pattern(regexp = TextRules.PRINTABLE_TEXT, message = TextRules.PRINTABLE_TEXT_MESSAGE)
        @Pattern(regexp = TextRules.HAS_LETTER_OR_DIGIT, message = TextRules.HAS_LETTER_OR_DIGIT_MESSAGE)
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
        name = TextRules.normalizeSpaces(name);
        address = TextRules.normalizeSpaces(address);
        latitude = latitude == null ? null : latitude.stripTrailingZeros();
        longitude = longitude == null ? null : longitude.stripTrailingZeros();
    }
}
