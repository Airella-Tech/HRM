package com.airella.hrm.security;

import java.text.Normalizer;
import java.util.regex.Pattern;

/** Cleans user text before it is used anywhere: no hidden characters, no look-alike tricks. */
public final class InputSanitizer {

    // Control characters except tab, new line, carriage return.
    private static final Pattern CONTROL = Pattern.compile("[\\p{Cntrl}&&[^\\r\\n\\t]]");
    // Zero-width and direction-control characters that can hide text from a human reader.
    private static final Pattern INVISIBLE =
            Pattern.compile("[\\u200B-\\u200F\\u202A-\\u202E\\u2060-\\u2064\\uFEFF]");
    private static final Pattern SPACES = Pattern.compile("[ \\t]+");
    private static final Pattern BLANK_LINES = Pattern.compile("(\\r?\\n){3,}");

    private InputSanitizer() {
    }

    public static String clean(String raw) {
        if (raw == null) {
            return "";
        }
        // NFKC turns full-width and other look-alike characters into plain ones.
        String text = Normalizer.normalize(raw, Normalizer.Form.NFKC);
        text = CONTROL.matcher(text).replaceAll("");
        text = INVISIBLE.matcher(text).replaceAll("");
        text = SPACES.matcher(text).replaceAll(" ");
        text = BLANK_LINES.matcher(text).replaceAll("\n\n");
        return text.trim();
    }
}