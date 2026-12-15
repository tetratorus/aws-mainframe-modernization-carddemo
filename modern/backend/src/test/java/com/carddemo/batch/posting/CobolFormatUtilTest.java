package com.carddemo.batch.posting;

import static org.assertj.core.api.Assertions.assertThat;

import com.carddemo.shared.util.ZonedDecimalParser;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;

class CobolFormatUtilTest {

    @Test
    void formatsDb2TimestampTo26Chars() {
        LocalDateTime dt = LocalDateTime.of(2022, 7, 6, 9, 5, 3, 780_000_000);
        String ts = CobolFormatUtil.formatDb2Timestamp(dt);
        assertThat(ts).isEqualTo("2022-07-06-09.05.03.780000");
        assertThat(ts).hasSize(26);
    }

    @Test
    void formatsCobolDetailAndTotalAmounts() {
        // PIC -ZZZ,ZZZ,ZZZ.ZZ (15 chars)
        assertThat(CobolFormatUtil.formatCobolAmount(new BigDecimal("5047.67"), false))
                .isEqualTo("       5,047.67");
        assertThat(CobolFormatUtil.formatCobolAmount(new BigDecimal("-9190.00"), false))
                .isEqualTo("-      9,190.00");
        assertThat(CobolFormatUtil.formatCobolAmount(new BigDecimal("0.50"), false))
                .isEqualTo("            .50");
        assertThat(CobolFormatUtil.formatCobolAmount(BigDecimal.ZERO, false))
                .isEqualTo("               ");

        // PIC +ZZZ,ZZZ,ZZZ.ZZ (15 chars)
        assertThat(CobolFormatUtil.formatCobolAmount(new BigDecimal("1234567.89"), true))
                .isEqualTo("+  1,234,567.89");
        assertThat(CobolFormatUtil.formatCobolAmount(new BigDecimal("-42.10"), true))
                .isEqualTo("-         42.10");
        assertThat(CobolFormatUtil.formatCobolAmount(BigDecimal.ZERO, true))
                .isEqualTo("               ");
    }

    @Test
    void zonedDecimalRoundTripsWithParser() {
        BigDecimal[] samples = {
                new BigDecimal("5047.67"),
                new BigDecimal("-9190.00"),
                new BigDecimal("-567.70"),
                new BigDecimal("0.00"),
                new BigDecimal("123456789.01")
        };
        for (BigDecimal expected : samples) {
            String encoded = CobolFormatUtil.formatZonedDecimal(expected, 11, 2);
            assertThat(encoded).hasSize(11);
            assertThat(ZonedDecimalParser.parse(encoded, 2)).isEqualByComparingTo(expected);
        }
    }

    @Test
    void parsesRealDailyTranAsciiSeedFile() throws Exception {
        Path file = Path.of("../../app/data/ASCII/dailytran.txt").toAbsolutePath().normalize();
        List<DailyTransactionRecord> records = DailyTransactionFileParser.parseFile(file);

        assertThat(records).hasSize(300);

        DailyTransactionRecord first = records.get(0);
        assertThat(first.tranId()).isEqualTo("0000000000683580");
        assertThat(first.tranTypeCd()).isEqualTo("01");
        assertThat(first.tranCatCd()).isEqualTo(1);
        assertThat(first.tranSource()).isEqualTo("POS TERM");
        assertThat(first.tranAmt()).isEqualByComparingTo(new BigDecimal("504.77"));
        assertThat(first.cardNum()).isEqualTo("4859452612877065");
        assertThat(first.origDate()).isEqualTo("2022-06-10");
        assertThat(first.toFixedWidth350()).hasSize(350);

        DailyTransactionRecord second = records.get(1);
        assertThat(second.tranTypeCd()).isEqualTo("03");
        assertThat(second.tranAmt()).isEqualByComparingTo(new BigDecimal("-919.00"));
    }
}
