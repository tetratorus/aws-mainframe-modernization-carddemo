package com.carddemo.online.accounts;

import com.carddemo.shared.util.DateUtil;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

/**
 * Exact COBOL validation routines ported from COACTVWC, COACTUPC, CSUTLDPY,
 * COCRDLIC, COCRDSLC, and COCRDUPC.
 */
public final class AccountCardValidators {

    private AccountCardValidators() {
    }

    /**
     * COACTVWC / COCRDSLC 2210-EDIT-ACCOUNT.
     */
    public static Optional<String> validateAccountNumberForView(String acctIdRaw) {
        if (acctIdRaw == null || acctIdRaw.isBlank()) {
            return Optional.of("Account number not provided");
        }
        String trimmed = acctIdRaw.trim();
        if (!trimmed.matches("\\d{1,11}") || Long.parseLong(trimmed) == 0L) {
            return Optional.of("Account number must be a non zero 11 digit number");
        }
        return Optional.empty();
    }

    /**
     * COACTUPC 1210-EDIT-ACCOUNT.
     */
    public static Optional<String> validateAccountNumberForUpdate(String acctIdRaw) {
        if (acctIdRaw == null || acctIdRaw.isBlank()) {
            return Optional.of("Account number not provided");
        }
        String trimmed = acctIdRaw.trim();
        if (!trimmed.matches("\\d{1,11}") || Long.parseLong(trimmed) == 0L) {
            return Optional.of("Account Number if supplied must be a 11 digit Non-Zero Number");
        }
        return Optional.empty();
    }

    /**
     * COCRDLIC 2210-EDIT-ACCOUNT (optional filter).
     */
    public static Optional<String> validateOptionalAccountFilter(String acctIdRaw) {
        if (acctIdRaw == null || acctIdRaw.isBlank()) {
            return Optional.empty();
        }
        String trimmed = acctIdRaw.trim();
        if (!trimmed.matches("\\d{1,11}") || Long.parseLong(trimmed) == 0L) {
            return Optional.of("ACCOUNT FILTER,IF SUPPLIED MUST BE A 11 DIGIT NUMBER");
        }
        return Optional.empty();
    }

    /**
     * COCRDLIC 2220-EDIT-CARD (optional filter).
     */
    public static Optional<String> validateOptionalCardFilter(String cardNumRaw) {
        if (cardNumRaw == null || cardNumRaw.isBlank()) {
            return Optional.empty();
        }
        String trimmed = cardNumRaw.trim();
        if (!trimmed.matches("\\d{16}") || trimmed.equals("0000000000000000")) {
            return Optional.of("CARD ID FILTER,IF SUPPLIED MUST BE A 16 DIGIT NUMBER");
        }
        return Optional.empty();
    }

    /**
     * COCRDSLC / COCRDUPC 2220-EDIT-CARD (required 16-digit card number).
     */
    public static Optional<String> validateRequiredCardNumber(String cardNumRaw) {
        if (cardNumRaw == null || cardNumRaw.isBlank()) {
            return Optional.of("Card number not provided");
        }
        String trimmed = cardNumRaw.trim();
        if (!trimmed.matches("\\d{16}") || trimmed.equals("0000000000000000")) {
            return Optional.of("Card number if supplied must be a 16 digit number");
        }
        return Optional.empty();
    }

    /**
     * COCRDUPC 1230-EDIT-NAME.
     */
    public static Optional<String> validateCardEmbossedName(String name) {
        if (name == null || name.isBlank()) {
            return Optional.of("Card name not provided");
        }
        if (!name.matches("[A-Za-z ]+")) {
            return Optional.of("Card name can only contain alphabets and spaces");
        }
        return Optional.empty();
    }

    /**
     * COCRDUPC 1240-EDIT-CARDSTATUS.
     */
    public static Optional<String> validateCardActiveStatus(String status) {
        if (status == null || status.isBlank()) {
            return Optional.of("Card Active Status must be Y or N");
        }
        if (!"Y".equals(status) && !"N".equals(status)) {
            return Optional.of("Card Active Status must be Y or N");
        }
        return Optional.empty();
    }

    /**
     * COCRDUPC 1250-EDIT-EXPIRY-MON.
     */
    public static Optional<String> validateCardExpiryMonth(String monthRaw) {
        if (monthRaw == null || monthRaw.isBlank()) {
            return Optional.of("Card expiry month must be between 1 and 12");
        }
        String trimmed = monthRaw.trim();
        if (!trimmed.matches("\\d{1,2}")) {
            return Optional.of("Card expiry month must be between 1 and 12");
        }
        int month = Integer.parseInt(trimmed);
        if (month < 1 || month > 12) {
            return Optional.of("Card expiry month must be between 1 and 12");
        }
        return Optional.empty();
    }

    /**
     * COCRDUPC 1260-EDIT-EXPIRY-YEAR (COBOL: 1950 THRU 2099).
     */
    public static Optional<String> validateCardExpiryYear(String yearRaw) {
        if (yearRaw == null || yearRaw.isBlank()) {
            return Optional.of("Invalid card expiry year");
        }
        String trimmed = yearRaw.trim();
        if (!trimmed.matches("\\d{4}")) {
            return Optional.of("Invalid card expiry year");
        }
        int year = Integer.parseInt(trimmed);
        if (year < 1950 || year > 2099) {
            return Optional.of("Invalid card expiry year");
        }
        return Optional.empty();
    }

    // ---- COACTUPC generic edits ----

    public static Optional<String> editMandatory(String varName, String value) {
        if (value == null || value.isBlank()) {
            return Optional.of(varName + " must be supplied.");
        }
        return Optional.empty();
    }

    public static Optional<String> editYesNo(String varName, String value) {
        if (value == null || value.isBlank() || "0".equals(value.trim())) {
            return Optional.of(varName + " must be supplied.");
        }
        String trimmed = value.trim();
        if (!"Y".equals(trimmed) && !"N".equals(trimmed)) {
            return Optional.of(varName + " must be Y or N.");
        }
        return Optional.empty();
    }

    public static Optional<String> editAlphaReqd(String varName, String value) {
        if (value == null || value.isBlank()) {
            return Optional.of(varName + " must be supplied.");
        }
        if (!value.matches("[A-Za-z ]+")) {
            return Optional.of(varName + " can have alphabets only.");
        }
        return Optional.empty();
    }

    public static Optional<String> editAlphaOpt(String varName, String value) {
        if (value == null || value.isBlank()) {
            return Optional.empty();
        }
        if (!value.matches("[A-Za-z ]+")) {
            return Optional.of(varName + " can have alphabets only.");
        }
        return Optional.empty();
    }

    public static Optional<String> editAlphanumReqd(String varName, String value) {
        if (value == null || value.isBlank()) {
            return Optional.of(varName + " must be supplied.");
        }
        if (!value.matches("[A-Za-z0-9 ]+")) {
            return Optional.of(varName + " can have numbers or alphabets only.");
        }
        return Optional.empty();
    }

    public static Optional<String> editAlphanumOpt(String varName, String value) {
        if (value == null || value.isBlank()) {
            return Optional.empty();
        }
        if (!value.matches("[A-Za-z0-9 ]+")) {
            return Optional.of(varName + " can have numbers or alphabets only.");
        }
        return Optional.empty();
    }

    public static Optional<String> editNumReqd(String varName, String value, int exactLen) {
        if (value == null || value.isBlank()) {
            return Optional.of(varName + " must be supplied.");
        }
        String trimmed = value.trim();
        if (trimmed.length() != exactLen || !trimmed.matches("\\d+")) {
            return Optional.of(varName + " must be all numeric.");
        }
        if (Long.parseLong(trimmed) == 0L) {
            return Optional.of(varName + " must not be zero.");
        }
        return Optional.empty();
    }

    public static Optional<String> editSignedDecimal(String varName, String value) {
        if (value == null || value.isBlank()) {
            return Optional.of(varName + " must be supplied.");
        }
        String cleaned = value.trim().replace(",", "").replace("$", "");
        try {
            new BigDecimal(cleaned);
            return Optional.empty();
        } catch (NumberFormatException ex) {
            return Optional.of(varName + " is not valid");
        }
    }

    public static BigDecimal parseSignedDecimal(String value) {
        String cleaned = value.trim().replace(",", "").replace("$", "");
        return new BigDecimal(cleaned);
    }

    /**
     * CSUTLDPY.cpy date validation (YYYY-MM-DD) using shared DateUtil (CSUTLDTC replacement).
     */
    public static Optional<String> editDate(String varName, String isoDate, boolean mustNotBeFuture) {
        if (isoDate == null || isoDate.isBlank()) {
            return Optional.of(varName + " must be supplied.");
        }
        String trimmed = isoDate.trim();
        if (!trimmed.matches("\\d{4}-\\d{2}-\\d{2}")) {
            return Optional.of(varName + " - Not a valid date...");
        }
        int year = Integer.parseInt(trimmed.substring(0, 4));
        int month = Integer.parseInt(trimmed.substring(5, 7));
        int day = Integer.parseInt(trimmed.substring(8, 10));
        if (year < 1900 || year > 2099) {
            return Optional.of(varName + " - Invalid year");
        }
        if (month < 1 || month > 12) {
            return Optional.of(varName + " - Invalid month");
        }
        if (day < 1 || day > 31) {
            return Optional.of(varName + " - Invalid day");
        }
        DateUtil.DateValidationResult res = DateUtil.validateDate(trimmed, "YYYY-MM-DD");
        if (!res.valid()) {
            return Optional.of(varName + " - Not a valid date...");
        }
        if (mustNotBeFuture && res.parsedDate().isAfter(LocalDate.now())) {
            return Optional.of(varName + " - Date of birth cannot be in future");
        }
        return Optional.empty();
    }

    /**
     * COACTUPC 1260-EDIT-US-PHONE-NUM.
     * Expected format when supplied: (999)999-9999 or blank.
     */
    public static Optional<String> editUsPhone(String varName, String phoneRaw) {
        if (phoneRaw == null || phoneRaw.isBlank()) {
            return Optional.empty();
        }
        String p = phoneRaw.trim();
        // Extract parts from (AAA)BBB-CCCC if formatted, otherwise treat as raw
        String partA = "";
        String partB = "";
        String partC = "";
        if (p.matches("\\(.*\\).*-.*")) {
            int closeParen = p.indexOf(')');
            int dash = p.indexOf('-', closeParen);
            partA = p.substring(1, closeParen).trim();
            partB = p.substring(closeParen + 1, dash).trim();
            partC = p.substring(dash + 1).trim();
        } else if (p.matches("\\d{10}")) {
            partA = p.substring(0, 3);
            partB = p.substring(3, 6);
            partC = p.substring(6, 10);
        } else {
            return Optional.of(varName + ": Area code must be A 3 digit number.");
        }

        if (partA.isEmpty() && partB.isEmpty() && partC.isEmpty()) {
            return Optional.empty();
        }
        if (partA.isEmpty()) {
            return Optional.of(varName + ": Area code must be supplied.");
        }
        if (!partA.matches("\\d{3}")) {
            return Optional.of(varName + ": Area code must be A 3 digit number.");
        }
        if (Integer.parseInt(partA) == 0) {
            return Optional.of(varName + ": Area code cannot be zero");
        }
        if (!LookupCodes.VALID_GENERAL_PURP_AREA_CODES.contains(partA)) {
            return Optional.of(varName + ": Not valid North America general purpose area code");
        }

        if (partB.isEmpty()) {
            return Optional.of(varName + ": Prefix code must be supplied.");
        }
        if (!partB.matches("\\d{3}")) {
            return Optional.of(varName + ": Prefix code must be A 3 digit number.");
        }
        if (Integer.parseInt(partB) == 0) {
            return Optional.of(varName + ": Prefix code cannot be zero");
        }

        if (partC.isEmpty()) {
            return Optional.of(varName + ": Line number code must be supplied.");
        }
        if (!partC.matches("\\d{4}")) {
            return Optional.of(varName + ": Line number code must be A 4 digit number.");
        }
        if (Integer.parseInt(partC) == 0) {
            return Optional.of(varName + ": Line number code cannot be zero");
        }

        return Optional.empty();
    }

    public static String normalizeUsPhone(String phoneRaw) {
        if (phoneRaw == null || phoneRaw.isBlank()) {
            return "";
        }
        String p = phoneRaw.trim();
        if (p.matches("\\d{10}")) {
            return "(" + p.substring(0, 3) + ")" + p.substring(3, 6) + "-" + p.substring(6, 10);
        }
        return p;
    }

    /**
     * COACTUPC 1265-EDIT-US-SSN (9 digits, optionally dashed XXX-XX-XXXX).
     */
    public static Optional<String> editUsSsn(String ssnRaw) {
        if (ssnRaw == null || ssnRaw.isBlank()) {
            return Optional.of("SSN: First 3 chars must be supplied.");
        }
        String digits = ssnRaw.trim().replace("-", "");
        if (digits.length() != 9 || !digits.matches("\\d{9}")) {
            return Optional.of("SSN: First 3 chars must be all numeric.");
        }
        String part1 = digits.substring(0, 3);
        String part2 = digits.substring(3, 5);
        String part3 = digits.substring(5, 9);

        Optional<String> err1 = editNumReqd("SSN: First 3 chars", part1, 3);
        if (err1.isPresent()) {
            return err1;
        }
        int p1 = Integer.parseInt(part1);
        if (p1 == 0 || p1 == 666 || (p1 >= 900 && p1 <= 999)) {
            return Optional.of("SSN: First 3 chars: should not be 000, 666, or between 900 and 999");
        }
        Optional<String> err2 = editNumReqd("SSN 4th & 5th chars", part2, 2);
        if (err2.isPresent()) {
            return err2;
        }
        return editNumReqd("SSN Last 4 chars", part3, 4);
    }

    public static Optional<String> editUsStateCode(String varName, String stateCode) {
        if (stateCode == null || stateCode.isBlank()) {
            return Optional.of(varName + " must be supplied.");
        }
        String upper = stateCode.trim().toUpperCase();
        if (!LookupCodes.VALID_US_STATE_CODES.contains(upper)) {
            return Optional.of(varName + ": is not a valid state code");
        }
        return Optional.empty();
    }

    public static Optional<String> editFicoScore(String varName, Integer ficoScore) {
        if (ficoScore == null) {
            return Optional.of(varName + " must be supplied.");
        }
        if (ficoScore < 300 || ficoScore > 850) {
            return Optional.of(varName + ": should be between 300 and 850");
        }
        return Optional.empty();
    }

    public static Optional<String> editUsStateZipCombo(String stateCode, String zipCode) {
        if (stateCode == null || zipCode == null) {
            return Optional.of("Invalid zip code for state");
        }
        String st = stateCode.trim().toUpperCase();
        String z = zipCode.trim();
        if (st.length() != 2 || z.length() < 5 || !z.substring(0, 5).matches("\\d{5}")) {
            return Optional.of("Invalid zip code for state");
        }
        String combo = st + z.substring(0, 2);
        if (!LookupCodes.VALID_US_STATE_ZIP_CD2_COMBOS.contains(combo)) {
            return Optional.of("Invalid zip code for state");
        }
        return Optional.empty();
    }
}
