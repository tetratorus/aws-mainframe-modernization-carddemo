package com.carddemo.shared.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class DateUtilTest {

    @Test
    void validatesValidDatesAndComputesLilianDays() {
        DateUtil.DateValidationResult res = DateUtil.validateDate("2022-06-10", "YYYY-MM-DD");
        assertThat(res.valid()).isTrue();
        assertThat(res.severity()).isZero();
        assertThat(res.resultText()).isEqualTo("Date is valid");
        assertThat(res.parsedDate()).isEqualTo(LocalDate.of(2022, 6, 10));
        assertThat(res.lilianDays()).isEqualTo(160581);

        DateUtil.DateValidationResult leap = DateUtil.validateDate("20240229", "YYYYMMDD");
        assertThat(leap.valid()).isTrue();
        assertThat(leap.parsedDate()).isEqualTo(LocalDate.of(2024, 2, 29));
    }

    @Test
    void rejectsInvalidDatesMatchingCsutldtcSemantics() {
        DateUtil.DateValidationResult badLeap = DateUtil.validateDate("2023-02-29", "YYYY-MM-DD");
        assertThat(badLeap.valid()).isFalse();
        assertThat(badLeap.severity()).isEqualTo(3);
        assertThat(badLeap.resultText()).isEqualTo("Datevalue error");

        DateUtil.DateValidationResult badMonth = DateUtil.validateDate("2022-13-01", "YYYY-MM-DD");
        assertThat(badMonth.valid()).isFalse();
        assertThat(badMonth.resultText()).isEqualTo("Invalid month");

        DateUtil.DateValidationResult nonNumeric = DateUtil.validateDate("202A-06-10", "YYYY-MM-DD");
        assertThat(nonNumeric.valid()).isFalse();
        assertThat(nonNumeric.resultText()).isEqualTo("Nonnumeric data");

        DateUtil.DateValidationResult shortDate = DateUtil.validateDate("2022-06", "YYYY-MM-DD");
        assertThat(shortDate.valid()).isFalse();
        assertThat(shortDate.resultText()).isEqualTo("Insufficient");

        DateUtil.DateValidationResult badMask = DateUtil.validateDate("2022-06-10", "UNKNOWN");
        assertThat(badMask.valid()).isFalse();
        assertThat(badMask.resultText()).isEqualTo("Bad Pic String");
    }

    @Test
    void convertsDatesMatchingCobdatftAsm() {
        DateUtil.DateConversionResult toIso = DateUtil.convertDate("1", "20220610", "1");
        assertThat(toIso.valid()).isTrue();
        assertThat(toIso.outputDate()).isEqualTo("2022-06-10");
        assertThat(toIso.errorMessage()).isEmpty();

        DateUtil.DateConversionResult toCompact = DateUtil.convertDate("2", "2022-06-10", "2");
        assertThat(toCompact.valid()).isTrue();
        assertThat(toCompact.outputDate()).isEqualTo("20220610");

        DateUtil.DateConversionResult invalidType = DateUtil.convertDate("9", "20220610", "1");
        assertThat(invalidType.valid()).isFalse();
        assertThat(invalidType.errorMessage()).isEqualTo("INVALID INPUT");

        DateUtil.DateConversionResult mismatchOut = DateUtil.convertDate("1", "20220610", "2");
        assertThat(mismatchOut.valid()).isFalse();
        assertThat(mismatchOut.errorMessage()).isEqualTo("INVALID INPUT");

        DateUtil.DateConversionResult alreadyDashed = DateUtil.convertDate("1", "2022-06-10", "1");
        assertThat(alreadyDashed.valid()).isFalse();
        assertThat(alreadyDashed.errorMessage()).isEqualTo("INVALID INPUT");
    }
}
