package com.carddemo.batch.interest;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;

/**
 * COBOL fixed-point arithmetic and PIC formatting utilities preserving exact
 * CBACT04C and CBSTM03A semantics.
 */
public final class CobolFormattingUtil {

    private static final BigDecimal TWELVE_HUNDRED = BigDecimal.valueOf(1200);

    private CobolFormattingUtil() {
    }

    /**
     * Exact COBOL arithmetic for CBACT04C paragraph 1300-COMPUTE-INTEREST:
     * {@code COMPUTE WS-MONTHLY-INT = (TRAN-CAT-BAL * DIS-INT-RATE) / 1200}
     * where {@code WS-MONTHLY-INT PIC S9(09)V99} without {@code ROUNDED}
     * truncates toward zero at 2 decimal places.
     */
    public static BigDecimal computeMonthlyInterest(BigDecimal categoryBalance, BigDecimal annualRatePercent) {
        return categoryBalance
                .multiply(annualRatePercent)
                .divide(TWELVE_HUNDRED, 2, RoundingMode.DOWN);
    }

    /**
     * Exact COBOL DB2 timestamp from CBACT04C paragraph Z-GET-DB2-FORMAT-TIMESTAMP:
     * {@code YYYY-MM-DD-HH.MM.SS.HH0000} (26 characters; hundredths of a second + "0000").
     */
    public static String formatDb2Timestamp(Instant instant, ZoneId zone) {
        ZonedDateTime dt = instant.atZone(zone);
        int centiseconds = dt.getNano() / 10_000_000;
        return String.format(
                "%04d-%02d-%02d-%02d.%02d.%02d.%02d0000",
                dt.getYear(),
                dt.getMonthValue(),
                dt.getDayOfMonth(),
                dt.getHour(),
                dt.getMinute(),
                dt.getSecond(),
                centiseconds
        );
    }

    /**
     * Exact COBOL {@code PIC 9(9).99-} formatting (13 characters):
     * 9 zero-padded integer digits, decimal point, 2 fractional digits,
     * trailing '-' when negative or ' ' when non-negative.
     */
    public static String formatPic9_9V99TrailingSign(BigDecimal value) {
        BigDecimal scaled = (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.DOWN);
        boolean negative = scaled.signum() < 0;
        BigDecimal abs = scaled.abs();
        long unscaled = abs.movePointRight(2).longValueExact();
        long whole = (unscaled / 100) % 1_000_000_000L;
        long cents = unscaled % 100;
        return String.format("%09d.%02d%c", whole, cents, negative ? '-' : ' ');
    }

    /**
     * Exact COBOL {@code PIC Z(9).99-} formatting (13 characters):
     * 9 space-padded integer positions (all leading zeros suppressed, so 0 -> 9 spaces),
     * decimal point, 2 fractional digits, trailing '-' when negative or ' ' when non-negative.
     */
    public static String formatPicZ9V99TrailingSign(BigDecimal value) {
        BigDecimal scaled = (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.DOWN);
        boolean negative = scaled.signum() < 0;
        BigDecimal abs = scaled.abs();
        long unscaled = abs.movePointRight(2).longValueExact();
        long whole = (unscaled / 100) % 1_000_000_000L;
        long cents = unscaled % 100;
        String wholeStr = whole == 0 ? "         " : String.format("%9d", whole);
        return String.format("%s.%02d%c", wholeStr, cents, negative ? '-' : ' ');
    }

    /**
     * Right-pads with spaces or truncates to exact fixed length, matching COBOL {@code MOVE} to {@code PIC X(n)}.
     */
    public static String padRight(String value, int length) {
        String s = value == null ? "" : value;
        if (s.length() >= length) {
            return s.substring(0, length);
        }
        return s + " ".repeat(length - s.length());
    }

    /**
     * Left-pads a non-negative integer with zeros to exact fixed width, matching COBOL {@code PIC 9(n)}.
     */
    public static String padLeftZero(long value, int width) {
        String s = Long.toString(Math.abs(value));
        if (s.length() >= width) {
            return s.substring(s.length() - width);
        }
        return "0".repeat(width - s.length()) + s;
    }

    /**
     * Exact COBOL {@code STRING source DELIMITED BY delimiter}:
     * returns the substring before the first occurrence of {@code delimiter},
     * or the entire string if {@code delimiter} does not appear.
     */
    public static String delimitedBy(String source, String delimiter) {
        if (source == null || source.isEmpty()) {
            return "";
        }
        int idx = source.indexOf(delimiter);
        return idx < 0 ? source : source.substring(0, idx);
    }
}
