package com.atlasroute.api.order;

import com.atlasroute.api.validation.TextRules;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record OrderRequest(
        @NotNull(message = "é obrigatório")
        @Positive(message = "deve ser maior que 0")
        Long customerId,

        @NotNull(message = "é obrigatório")
        @DecimalMin(value = "0", inclusive = false, message = "deve ser maior que 0")
        @Digits(integer = 8, fraction = Order.WEIGHT_SCALE,
                message = "deve ter no máximo 8 dígitos inteiros e 2 casas decimais")
        BigDecimal weightKg,

        @NotNull(message = "é obrigatório")
        @DecimalMin(value = "0", inclusive = false, message = "deve ser maior que 0")
        @Digits(integer = 5, fraction = Order.VOLUME_SCALE,
                message = "deve ter no máximo 5 dígitos inteiros e 3 casas decimais")
        BigDecimal volumeM3,

        @Size(max = Order.NOTES_MAX_LENGTH, message = "deve ter no máximo 500 caracteres")
        @Pattern(regexp = TextRules.PRINTABLE_TEXT, message = TextRules.PRINTABLE_TEXT_MESSAGE)
        @Pattern(regexp = TextRules.HAS_LETTER_OR_DIGIT, message = TextRules.HAS_LETTER_OR_DIGIT_MESSAGE)
        String notes
) {

    public OrderRequest {
        weightKg = weightKg == null ? null : weightKg.stripTrailingZeros();
        volumeM3 = volumeM3 == null ? null : volumeM3.stripTrailingZeros();
        notes = TextRules.normalizeSpaces(notes);
        notes = notes == null || notes.isEmpty() ? null : notes;
    }
}
