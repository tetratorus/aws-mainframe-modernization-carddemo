package com.carddemo.online.accounts;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AccountCardValidatorsTest {

    @Test
    void accountNumberValidationMatchesCobolMessages() {
        assertEquals("Account number not provided",
                AccountCardValidators.validateAccountNumberForView("   ").orElseThrow());
        assertEquals("Account number must be a non zero 11 digit number",
                AccountCardValidators.validateAccountNumberForView("00000000000").orElseThrow());
        assertEquals("Account number must be a non zero 11 digit number",
                AccountCardValidators.validateAccountNumberForView("ABC123").orElseThrow());
        assertTrue(AccountCardValidators.validateAccountNumberForView("00000000001").isEmpty());

        assertEquals("Account Number if supplied must be a 11 digit Non-Zero Number",
                AccountCardValidators.validateAccountNumberForUpdate("0").orElseThrow());
    }

    @Test
    void cardValidationMatchesCobolMessages() {
        assertEquals("Card number not provided",
                AccountCardValidators.validateRequiredCardNumber("").orElseThrow());
        assertEquals("Card number if supplied must be a 16 digit number",
                AccountCardValidators.validateRequiredCardNumber("12345").orElseThrow());
        assertTrue(AccountCardValidators.validateRequiredCardNumber("0500024453765740").isEmpty());

        assertEquals("Card name not provided",
                AccountCardValidators.validateCardEmbossedName(" ").orElseThrow());
        assertEquals("Card name can only contain alphabets and spaces",
                AccountCardValidators.validateCardEmbossedName("Jane123").orElseThrow());
        assertTrue(AccountCardValidators.validateCardEmbossedName("Jane Doe").isEmpty());

        assertEquals("Card Active Status must be Y or N",
                AccountCardValidators.validateCardActiveStatus("X").orElseThrow());
        assertEquals("Card expiry month must be between 1 and 12",
                AccountCardValidators.validateCardExpiryMonth("13").orElseThrow());
        assertEquals("Invalid card expiry year",
                AccountCardValidators.validateCardExpiryYear("1949").orElseThrow());
        assertTrue(AccountCardValidators.validateCardExpiryYear("2030").isEmpty());
    }

    @Test
    void ssnFicoStateZipAndPhoneValidationMatchCobolRules() {
        assertEquals("SSN: First 3 chars: should not be 000, 666, or between 900 and 999",
                AccountCardValidators.editUsSsn("666-12-3456").orElseThrow());
        assertEquals("SSN: First 3 chars: should not be 000, 666, or between 900 and 999",
                AccountCardValidators.editUsSsn("901-12-3456").orElseThrow());
        assertTrue(AccountCardValidators.editUsSsn("123-45-6789").isEmpty());

        assertEquals("FICO Score: should be between 300 and 850",
                AccountCardValidators.editFicoScore("FICO Score", 250).orElseThrow());
        assertTrue(AccountCardValidators.editFicoScore("FICO Score", 720).isEmpty());

        assertEquals("State: is not a valid state code",
                AccountCardValidators.editUsStateCode("State", "ZZ").orElseThrow());
        assertTrue(AccountCardValidators.editUsStateCode("State", "CA").isEmpty());

        assertEquals("Invalid zip code for state",
                AccountCardValidators.editUsStateZipCombo("CA", "10001").orElseThrow());
        assertTrue(AccountCardValidators.editUsStateZipCombo("CA", "94105").isEmpty());

        assertTrue(AccountCardValidators.editUsPhone("Phone 1", "").isEmpty());
        assertEquals("Phone 1: Not valid North America general purpose area code",
                AccountCardValidators.editUsPhone("Phone 1", "(111)555-1234").orElseThrow());
        assertTrue(AccountCardValidators.editUsPhone("Phone 1", "(212)555-1234").isEmpty());
    }

    @Test
    void dateValidationRejectsInvalidAndFutureDob() {
        assertTrue(AccountCardValidators.editDate("Open Date", "2024-02-29", false).isEmpty());
        assertTrue(AccountCardValidators.editDate("Open Date", "2023-02-29", false).isPresent());
        assertEquals("Date of birth - Date of birth cannot be in future",
                AccountCardValidators.editDate("Date of birth", "2099-01-01", true).orElseThrow());
    }
}
