package com.carddemo.batch.interest;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class CobolFormattingUtilTest {

    @Test
    void computeMonthlyInterestTruncatesTowardZeroWithoutRounding() {
        // 194.00 * 15.00 / 1200 = 2.425 -> COBOL without ROUNDED truncates to 2.42 (not 2.43)
        assertThat(CobolFormattingUtil.computeMonthlyInterest(
                new BigDecimal("194.00"), new BigDecimal("15.00")))
                .isEqualByComparingTo("2.42");

        // Negative truncation toward zero: -194.00 * 15.00 / 1200 = -2.425 -> -2.42
        assertThat(CobolFormattingUtil.computeMonthlyInterest(
                new BigDecimal("-194.00"), new BigDecimal("15.00")))
                .isEqualByComparingTo("-2.42");

        // 333.33 * 25.00 / 1200 = 6.944375 -> 6.94
        assertThat(CobolFormattingUtil.computeMonthlyInterest(
                new BigDecimal("333.33"), new BigDecimal("25.00")))
                .isEqualByComparingTo("6.94");

        // 100.00 * 15.00 / 1200 = 1.25 exact
        assertThat(CobolFormattingUtil.computeMonthlyInterest(
                new BigDecimal("100.00"), new BigDecimal("15.00")))
                .isEqualByComparingTo("1.25");

        // Zero balance -> 0.00
        assertThat(CobolFormattingUtil.computeMonthlyInterest(
                new BigDecimal("0.00"), new BigDecimal("15.00")))
                .isEqualByComparingTo("0.00");
    }

    @Test
    void formatDb2TimestampMatchesCobolZGetDb2FormatTimestamp() {
        Instant instant = Instant.parse("2022-07-18T14:05:09.379Z");
        String ts = CobolFormattingUtil.formatDb2Timestamp(instant, ZoneOffset.UTC);
        assertThat(ts).isEqualTo("2022-07-18-14.05.09.370000");
        assertThat(ts).hasSize(26);
    }

    @Test
    void formatPic9_9V99TrailingSignMatchesCobolEditedPicture() {
        assertThat(CobolFormattingUtil.formatPic9_9V99TrailingSign(new BigDecimal("194.00")))
                .isEqualTo("000000194.00 ");
        assertThat(CobolFormattingUtil.formatPic9_9V99TrailingSign(new BigDecimal("-194.00")))
                .isEqualTo("000000194.00-");
        assertThat(CobolFormattingUtil.formatPic9_9V99TrailingSign(BigDecimal.ZERO))
                .isEqualTo("000000000.00 ");
    }

    @Test
    void formatPicZ9V99TrailingSignSuppressesLeadingZeros() {
        assertThat(CobolFormattingUtil.formatPicZ9V99TrailingSign(new BigDecimal("504.77")))
                .isEqualTo("      504.77 ");
        assertThat(CobolFormattingUtil.formatPicZ9V99TrailingSign(new BigDecimal("-919.00")))
                .isEqualTo("      919.00-");
        assertThat(CobolFormattingUtil.formatPicZ9V99TrailingSign(BigDecimal.ZERO))
                .isEqualTo("         .00 ");
        assertThat(CobolFormattingUtil.formatPicZ9V99TrailingSign(new BigDecimal("0.50")))
                .isEqualTo("         .50 ");
    }

    @Test
    void delimitedByMatchesCobolStringSemantics() {
        assertThat(CobolFormattingUtil.delimitedBy("West Bernita", " ")).isEqualTo("West");
        assertThat(CobolFormattingUtil.delimitedBy("618 Deshaun Route   ", "  ")).isEqualTo("618 Deshaun Route");
        assertThat(CobolFormattingUtil.delimitedBy("", " ")).isEqualTo("");
    }
}
