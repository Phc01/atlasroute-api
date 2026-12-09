package com.atlasroute.api.validation;

import java.util.regex.Pattern;

public final class TextRules {

    public static final String PRINTABLE_TEXT = "^(?:[^\\p{Cc}\\p{Cf}\\p{Cs}]|[\\u200C\\u200D])*$";
    public static final String PRINTABLE_TEXT_MESSAGE =
            "não pode ter quebra de linha, caracteres de controle nem caracteres invisíveis";

    public static final String HAS_LETTER_OR_DIGIT = "(?s)^$|^.*[\\p{L}\\p{N}].*$";
    public static final String HAS_LETTER_OR_DIGIT_MESSAGE = "deve ter ao menos uma letra ou número";

    private static final Pattern INVISIBLE = Pattern.compile("[\\u200B\\u2060\\uFEFF\\u115F\\u1160\\u3164\\uFFA0\\u2800]");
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
