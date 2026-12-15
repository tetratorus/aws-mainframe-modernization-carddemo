package com.carddemo.shared.util;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.time.temporal.ChronoUnit;
import java.util.Map;

/**
 * Replaces COBOL {@code CSUTLDTC.cbl} (IBM LE CEEDAYS date validation) and
 * HLASM {@code app/asm/COBDATFT.asm} (date format conversion between YYYYMMDD and YYYY-MM-DD).
 */
public final class DateUtil {

    private static final LocalDate LILIAN_EPOCH = LocalDate.of(1582, 10, 14);
    private static final LocalDate MAX_LILIAN_DATE = LocalDate.of(9999, 12, 31);

    private static final Map<String, DateTimeFormatter> FORMATTERS = Map.of(
            "YYYY-MM-DD", DateTimeFormatter.ofPattern("uuuu-MM-dd").withResolverStyle(ResolverStyle.STRICT),
            "YYYYMMDD", DateTimeFormatter.ofPattern("uuuuMMdd").withResolverStyle(ResolverStyle.STRICT),
            "MM/DD/YYYY", DateTimeFormatter.ofPattern("MM/dd/uuuu").withResolverStyle(ResolverStyle.STRICT),
            "MM-DD-YYYY", DateTimeFormatter.ofPattern("MM-dd-uuuu").withResolverStyle(ResolverStyle.STRICT),
            "DD-MM-YYYY", DateTimeFormatter.ofPattern("dd-MM-uuuu").withResolverStyle(ResolverStyle.STRICT),
            "DD/MM/YYYY", DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT)
    );

    private DateUtil() {
    }

    public record DateValidationResult(
            boolean valid,
            int severity,
            int msgNo,
            String resultText,
            Integer lilianDays,
            LocalDate parsedDate
    ) {
        public String formattedSummary(String inputDate, String mask) {
            return String.format("%04dMesg Code:%04d %-15s TstDate:%-10s Mask used:%-10s",
                    severity, msgNo, resultText, inputDate == null ? "" : inputDate, mask == null ? "" : mask);
        }
    }

    public record DateConversionResult(
            boolean valid,
            String outputDate,
            String errorMessage
    ) {
    }

    /**
     * Validates a date string against a COBOL/CEEDAYS picture mask (e.g. {@code YYYY-MM-DD}, {@code YYYYMMDD}).
     */
    public static DateValidationResult validateDate(String dateStr, String formatMask) {
        if (dateStr == null || dateStr.isBlank()) {
            return new DateValidationResult(false, 3, 2507, "Insufficient", null, null);
        }
        if (formatMask == null || formatMask.isBlank()) {
            return new DateValidationResult(false, 3, 2518, "Bad Pic String", null, null);
        }

        String trimmedDate = dateStr.trim();
        String normalizedMask = formatMask.trim().toUpperCase();
        DateTimeFormatter formatter = FORMATTERS.get(normalizedMask);
        if (formatter == null) {
            return new DateValidationResult(false, 3, 2518, "Bad Pic String", null, null);
        }
        if (trimmedDate.length() < normalizedMask.length()) {
            return new DateValidationResult(false, 3, 2507, "Insufficient", null, null);
        }

        for (int i = 0; i < normalizedMask.length(); i++) {
            char m = normalizedMask.charAt(i);
            char c = trimmedDate.charAt(i);
            if ((m == 'Y' || m == 'M' || m == 'D') && !Character.isDigit(c)) {
                return new DateValidationResult(false, 3, 2520, "Nonnumeric data", null, null);
            }
        }

        try {
            LocalDate parsed = LocalDate.parse(trimmedDate, formatter);
            if (!parsed.isAfter(LILIAN_EPOCH) || parsed.isAfter(MAX_LILIAN_DATE)) {
                return new DateValidationResult(false, 3, 2513, "Unsupp. Range", null, null);
            }
            int lilian = (int) ChronoUnit.DAYS.between(LILIAN_EPOCH, parsed);
            return new DateValidationResult(true, 0, 0, "Date is valid", lilian, parsed);
        } catch (DateTimeParseException ex) {
            String msg = ex.getMessage() != null ? ex.getMessage() : "";
            if (msg.contains("MonthOfYear")) {
                return new DateValidationResult(false, 3, 2517, "Invalid month", null, null);
            }
            return new DateValidationResult(false, 3, 2508, "Datevalue error", null, null);
        }
    }

    /**
     * Converts dates matching HLASM {@code COBDATFT.asm} ({@code COCDATFT}):
     * <ul>
     *   <li>{@code inputType="1"}, {@code outputType!="2"}: {@code YYYYMMDD} -&gt; {@code YYYY-MM-DD}</li>
     *   <li>{@code inputType="2"}, {@code outputType!="1"}: {@code YYYY-MM-DD} -&gt; {@code YYYYMMDD}</li>
     * </ul>
     */
    public static DateConversionResult convertDate(String inputType, String inputDate, String outputType) {
        if (inputType == null || inputDate == null) {
            return new DateConversionResult(false, "", "INVALID INPUT");
        }
        String inType = inputType.trim();
        String outType = outputType == null ? "" : outputType.trim();
        String inDate = inputDate.trim();

        if ("1".equals(inType)) {
            if ("2".equals(outType) || inDate.length() < 8 || inDate.charAt(4) == '-') {
                return new DateConversionResult(false, "", "INVALID INPUT");
            }
            String converted = inDate.substring(0, 4) + "-" + inDate.substring(4, 6) + "-" + inDate.substring(6, 8);
            return new DateConversionResult(true, converted, "");
        }
        if ("2".equals(inType)) {
            if ("1".equals(outType) || inDate.length() < 10) {
                return new DateConversionResult(false, "", "INVALID INPUT");
            }
            String converted = inDate.substring(0, 4) + inDate.substring(5, 7) + inDate.substring(8, 10);
            return new DateConversionResult(true, converted, "");
        }
        return new DateConversionResult(false, "", "INVALID INPUT");
    }

    public static String formatCompactToIso(String yyyymmdd) {
        DateConversionResult res = convertDate("1", yyyymmdd, "1");
        if (!res.valid()) {
            throw new IllegalArgumentException("Invalid YYYYMMDD date: " + yyyymmdd);
        }
        return res.outputDate();
    }

    public static String formatIsoToCompact(String isoDate) {
        DateConversionResult res = convertDate("2", isoDate, "2");
        if (!res.valid()) {
            throw new IllegalArgumentException("Invalid YYYY-MM-DD date: " + isoDate);
        }
        return res.outputDate();
    }
}
