package com.carddemo.batch.posting;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDateTime;
import java.util.Locale;

/**
 * Formatting helpers matching COBOL fixed-point numeric editing, DB2 timestamp
 * generation ({@code Z-GET-DB2-FORMAT-TIMESTAMP}), and fixed-width padding.
 */
public final class CobolFormatUtil {

    private static final DecimalFormatSymbols US_SYMBOLS = DecimalFormatSymbols.getInstance(Locale.US);

    private CobolFormatUtil() {
    }

    /**
     * Exact COBOL scale-2 normalization (truncation toward zero when no ROUNDED phrase is present).
     */
    public static BigDecimal scale2(BigDecimal value) {
        if (value == null) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.DOWN);
        }
        return value.setScale(2, RoundingMode.DOWN);
    }

    /**
     * Formats a {@link LocalDateTime} into the 26-character DB2 timestamp produced by
     * {@code CBTRN02C.cbl} paragraph {@code Z-GET-DB2-FORMAT-TIMESTAMP}:
     * {@code YYYY-MM-DD-HH.MM.SS.CC0000}.
     */
    public static String formatDb2Timestamp(LocalDateTime dateTime) {
        int centiseconds = dateTime.getNano() / 10_000_000;
        return String.format(
                "%04d-%02d-%02d-%02d.%02d.%02d.%02d0000",
                dateTime.getYear(),
                dateTime.getMonthValue(),
                dateTime.getDayOfMonth(),
                dateTime.getHour(),
                dateTime.getMinute(),
                dateTime.getSecond(),
                centiseconds
        );
    }

    /**
     * Formats a {@link BigDecimal} using COBOL fixed-sign zero-suppressed picture clauses from
     * {@code CVTRA07Y.cpy}:
     * <ul>
     *   <li>{@code alwaysShowSign == false}: {@code PIC -ZZZ,ZZZ,ZZZ.ZZ} (15 chars)</li>
     *   <li>{@code alwaysShowSign == true}: {@code PIC +ZZZ,ZZZ,ZZZ.ZZ} (15 chars)</li>
     * </ul>
     */
    public static String formatCobolAmount(BigDecimal value, boolean alwaysShowSign) {
        BigDecimal scaled = scale2(value);
        if (scaled.compareTo(BigDecimal.ZERO) == 0) {
            return " ".repeat(15);
        }

        boolean negative = scaled.signum() < 0;
        char signChar = negative ? '-' : (alwaysShowSign ? '+' : ' ');

        BigDecimal abs = scaled.abs();
        long unscaledCents = abs.movePointRight(2).longValue();
        long whole = (unscaledCents / 100L) % 1_000_000_000L;
        long cents = unscaledCents % 100L;

        String body;
        if (whole == 0L) {
            body = String.format(".%02d", cents);
        } else {
            DecimalFormat intFmt = new DecimalFormat("#,###", US_SYMBOLS);
            body = intFmt.format(whole) + String.format(".%02d", cents);
        }

        int pad = Math.max(0, 14 - body.length());
        return signChar + " ".repeat(pad) + body;
    }

    /**
     * Right-pads with spaces or truncates to exact COBOL {@code PIC X(length)}.
     */
    public static String padRight(String value, int length) {
        String s = value == null ? "" : value;
        if (s.length() >= length) {
            return s.substring(0, length);
        }
        return s + " ".repeat(length - s.length());
    }

    /**
     * Zero-pads an unsigned integer to exact COBOL {@code PIC 9(length)}.
     */
    public static String padLeftZero(long value, int length) {
        long abs = Math.abs(value);
        String digits = Long.toString(abs);
        if (digits.length() >= length) {
            return digits.substring(digits.length() - length);
        }
        return "0".repeat(length - digits.length()) + digits;
    }

    /**
     * Encodes a {@link BigDecimal} as IBM ASCII signed zoned decimal with trailing overpunch
     * matching {@code ZonedDecimalParser.parse}.
     */
    public static String formatZonedDecimal(BigDecimal value, int totalDigits, int scale) {
        BigDecimal scaled = (value == null ? BigDecimal.ZERO : value).setScale(scale, RoundingMode.DOWN);
        boolean negative = scaled.signum() < 0;
        long unscaled = scaled.abs().movePointRight(scale).longValue();
        String digits = padLeftZero(unscaled, totalDigits);
        int lastDigit = digits.charAt(digits.length() - 1) - '0';
        char overpunch;
        if (negative) {
            overpunch = (lastDigit == 0) ? '}' : (char) ('J' + lastDigit - 1);
        } else {
            overpunch = (lastDigit == 0) ? '{' : (char) ('A' + lastDigit - 1);
        }
        return digits.substring(0, digits.length() - 1) + overpunch;
    }
}
