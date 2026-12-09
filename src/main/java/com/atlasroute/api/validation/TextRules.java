package com.atlasroute.api.validation;

import java.util.regex.Pattern;

public final class TextRules {

    public static final String PRINTABLE_TEXT = "^[^\\p{Cntrl}\\p{Cs}]*$";
    public static final String PRINTABLE_TEXT_MESSAGE = "não pode ter quebra de linha nem caracteres de controle";

    private static final Pattern INVISIBLE = Pattern.compile("[\\u200B\\u2060\\uFEFF]");
    private static final Pattern SPACES = Pattern.compile("\\p{Z}+");

    private TextRules() {
    }

    public static String normalizeSpaces(String text) {
        if (text == null) {
            return null;
        }
        String visible = INVISIBLE.matcher(text).replaceAll("");
        return SPACES.matcher(visible).replaceAll(" ").strip();
    }
}
