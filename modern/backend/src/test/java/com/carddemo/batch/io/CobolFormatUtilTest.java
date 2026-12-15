package com.carddemo.batch.io;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class CobolFormatUtilTest {

    @Test
    void zonedDecimalRoundTripsPositiveNegativeAndZero() {
        BigDecimal[] samples = {
                new BigDecimal("0.00"),
                new BigDecimal("194.00"),
                new BigDecimal("504.77"),
                new BigDecimal("-919.00"),
                new BigDecimal("-1025.35"),
                new BigDecimal("1234567890.12")
        };

        for (BigDecimal sample : samples) {
            String encoded = CobolFormatUtil.formatZonedSigned(sample, 12, 2);
            assertThat(encoded).hasSize(12);
            BigDecimal decoded = CobolFormatUtil.parseZonedSigned(encoded, 2);
            assertThat(decoded).isEqualByComparingTo(sample);
        }

        assertThat(CobolFormatUtil.formatZonedSigned(new BigDecimal("194.00"), 12, 2))
                .isEqualTo("00000001940{");
        assertThat(CobolFormatUtil.formatZonedSigned(new BigDecimal("-919.00"), 11, 2))
                .isEqualTo("0000009190}");
    }

    @Test
    void comp3EncodesAndDecodesExactPackedDecimals() {
        byte[] pos = CobolFormatUtil.encodeComp3(new BigDecimal("2525.00"), 12, 2, true);
        assertThat(pos).hasSize(7);
        assertThat(pos[6] & 0x0F).isEqualTo(0x0C);
        assertThat(CobolFormatUtil.decodeComp3(pos, 0, 7, 2)).isEqualByComparingTo("2525.00");

        byte[] neg = CobolFormatUtil.encodeComp3(new BigDecimal("-2500.00"), 12, 2, true);
        assertThat(neg).hasSize(7);
        assertThat(neg[6] & 0x0F).isEqualTo(0x0D);
        assertThat(CobolFormatUtil.decodeComp3(neg, 0, 7, 2)).isEqualByComparingTo("-2500.00");

        byte[] fico = CobolFormatUtil.encodeComp3(new BigDecimal("780"), 3, 0, false);
        assertThat(fico).hasSize(2);
        assertThat(fico[1] & 0x0F).isEqualTo(0x0F);
        assertThat(CobolFormatUtil.decodeComp3(fico, 0, 2, 0)).isEqualByComparingTo("780");

        byte[] tranAmt = CobolFormatUtil.encodeComp3(new BigDecimal("-919.00"), 11, 2, true);
        assertThat(tranAmt).hasSize(6);
        assertThat(CobolFormatUtil.decodeComp3(tranAmt, 0, 6, 2)).isEqualByComparingTo("-919.00");
    }

    @Test
    void compBinaryEncodesAndDecodes2And4And8Bytes() {
        byte[] b2 = CobolFormatUtil.encodeComp(999L, 2);
        assertThat(CobolFormatUtil.decodeCompUnsigned(b2, 0, 2)).isEqualTo(999L);

        byte[] b4 = CobolFormatUtil.encodeComp(123456789L, 4);
        assertThat(CobolFormatUtil.decodeCompUnsigned(b4, 0, 4)).isEqualTo(123456789L);

        byte[] b8 = CobolFormatUtil.encodeComp(-250050L, 8);
        assertThat(CobolFormatUtil.decodeCompSigned(b8, 0, 8)).isEqualTo(-250050L);
    }
}
