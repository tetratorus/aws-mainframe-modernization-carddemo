package com.carddemo.shared.util;

import java.math.BigDecimal;

/**
 * Parses IBM mainframe ASCII-encoded signed zoned decimals (overpunched trailing sign)
 * into exact {@link BigDecimal} values.
 */
public final class ZonedDecimalParser {

    private ZonedDecimalParser() {
    }

    public static BigDecimal parse(String raw, int scale) {
        if (raw == null) {
            return BigDecimal.ZERO.setScale(scale);
        }
        String s = raw.trim();
        if (s.isEmpty()) {
            return BigDecimal.ZERO.setScale(scale);
        }

        boolean negative = false;
        if (s.startsWith("-")) {
            negative = true;
            s = s.substring(1);
        } else if (s.startsWith("+")) {
            s = s.substring(1);
        }

        char last = s.charAt(s.length() - 1);
        char lastDigit;
        if (last >= '0' && last <= '9') {
            lastDigit = last;
        } else if (last == '{') {
            lastDigit = '0';
        } else if (last >= 'A' && last <= 'I') {
            lastDigit = (char) ('1' + (last - 'A'));
        } else if (last == '}') {
            negative = true;
            lastDigit = '0';
        } else if (last >= 'J' && last <= 'R') {
            negative = true;
            lastDigit = (char) ('1' + (last - 'J'));
        } else {
            throw new IllegalArgumentException("Invalid zoned decimal overpunch character '" + last + "' in: " + raw);
        }

        String digits = s.substring(0, s.length() - 1) + lastDigit;
        long unscaled = Long.parseLong(digits);
        if (negative) {
            unscaled = -unscaled;
        }
        return BigDecimal.valueOf(unscaled, scale);
    }
}
