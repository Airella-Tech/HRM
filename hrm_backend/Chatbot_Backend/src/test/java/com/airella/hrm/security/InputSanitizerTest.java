package com.airella.hrm.security;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class InputSanitizerTest {

    @Test
    void removesControlAndInvisibleCharacters() {
        assertThat(InputSanitizer.clean("Hel\u200Blo\u0007 wor\uFEFFld")).isEqualTo("Hello world");
    }

    @Test
    void foldsFullWidthLookAlikesToPlainText() {
        assertThat(InputSanitizer.clean("ｉｇｎｏｒｅ rules")).isEqualTo("ignore rules");
    }

    @Test
    void collapsesSpacesAndBlankLinesAndTrims() {
        assertThat(InputSanitizer.clean("  hello    there \n\n\n\n bye  ")).isEqualTo("hello there \n\n bye");
    }

    @Test
    void nullBecomesEmpty() {
        assertThat(InputSanitizer.clean(null)).isEmpty();
    }
}