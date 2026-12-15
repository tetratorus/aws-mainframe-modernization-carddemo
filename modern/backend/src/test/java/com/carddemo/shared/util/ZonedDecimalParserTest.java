package com.carddemo.shared.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class ZonedDecimalParserTest {

    @Test
    void parsesPositiveOverpunchValues() {
        assertThat(ZonedDecimalParser.parse("00000001940{", 2)).isEqualByComparingTo("194.00");
        assertThat(ZonedDecimalParser.parse("0000005047G", 2)).isEqualByComparingTo("504.77");
        assertThat(ZonedDecimalParser.parse("0000000678H", 2)).isEqualByComparingTo("67.88");
        assertThat(ZonedDecimalParser.parse("00150{", 2)).isEqualByComparingTo("15.00");
        assertThat(ZonedDecimalParser.parse("000001A", 2)).isEqualByComparingTo("0.11");
        assertThat(ZonedDecimalParser.parse("000001I", 2)).isEqualByComparingTo("0.19");
    }

    @Test
    void parsesNegativeOverpunchValues() {
        assertThat(ZonedDecimalParser.parse("0000009190}", 2)).isEqualByComparingTo("-919.00");
        assertThat(ZonedDecimalParser.parse("000001J", 2)).isEqualByComparingTo("-0.11");
        assertThat(ZonedDecimalParser.parse("000001R", 2)).isEqualByComparingTo("-0.19");
    }

    @Test
    void parsesPlainAndBlankValues() {
        assertThat(ZonedDecimalParser.parse("00000012345", 2)).isEqualByComparingTo("123.45");
        assertThat(ZonedDecimalParser.parse("", 2)).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(ZonedDecimalParser.parse(null, 2)).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void rejectsInvalidOverpunch() {
        assertThatThrownBy(() -> ZonedDecimalParser.parse("00012Z", 2))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
