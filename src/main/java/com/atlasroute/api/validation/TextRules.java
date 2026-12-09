package com.atlasroute.api.validation;

public final class TextRules {

    public static final String PRINTABLE_TEXT = "^[^\\p{Cntrl}\\p{Cs}]*$";
    public static final String PRINTABLE_TEXT_MESSAGE = "não pode ter quebra de linha nem caracteres de controle";

    private TextRules() {
    }
}
