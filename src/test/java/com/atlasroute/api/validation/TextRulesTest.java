package com.atlasroute.api.validation;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class TextRulesTest {

    @ParameterizedTest
    @ValueSource(strings = {"Mercado São João", "Rua Ç, nº 10 - apto 3", "Café 🍎☕", "Ana  Souza", ""})
    void shouldAcceptPrintableTextIncludingAccentsAndEmoji(String text) {
        // Arrange
        var rule = TextRules.PRINTABLE_TEXT;

        // Act
        var matches = text.matches(rule);

        // Assert
        assertThat(matches).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"a\u0000b", "Rua A\n100", "Rua\tA", "a\u0007", "a\u007f", "Rua \ud800", "\udc00x"})
    void shouldRejectControlCharactersAndLoneSurrogates(String text) {
        // Arrange
        var rule = TextRules.PRINTABLE_TEXT;

        // Act
        var matches = text.matches(rule);

        // Assert
        assertThat(matches).isFalse();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            " Ana  Souza |Ana Souza",
            "​Ana⁠ Souza﻿|Ana Souza",
            "  Ana   Souza  |Ana Souza",
            "Ana Souza|Ana Souza"})
    void shouldTurnUnicodeSpacesIntoOneSpaceAndDropZeroWidthCharacters(String typed, String expected) {
        // Arrange
        var text = typed;

        // Act
        var normalized = TextRules.normalizeSpaces(text);

        // Assert
        assertThat(normalized).isEqualTo(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {" ", "​", " ​﻿", "  "})
    void shouldTurnInvisibleOnlyTextIntoEmpty(String typed) {
        // Arrange
        var text = typed;

        // Act
        var normalized = TextRules.normalizeSpaces(text);

        // Assert: vazio, então o @NotBlank recusa
        assertThat(normalized).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Família 👨‍👩‍👧", "a\tb"})
    void shouldKeepZeroWidthJoinerAndLeaveControlCharactersForValidation(String typed) {
        // Arrange
        var text = typed;

        // Act
        var normalized = TextRules.normalizeSpaces(text);

        // Assert
        assertThat(normalized).isEqualTo(typed);
    }
}
