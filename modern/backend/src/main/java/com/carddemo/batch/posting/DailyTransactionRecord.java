package com.carddemo.batch.posting;

import java.math.BigDecimal;

/**
 * In-memory representation of {@code CVTRA06Y.cpy} ({@code DALYTRAN-RECORD}, RECLN = 350).
 */
public record DailyTransactionRecord(
        String tranId,
        String tranTypeCd,
        int tranCatCd,
        String tranSource,
        String tranDesc,
        BigDecimal tranAmt,
        Long merchantId,
        String merchantName,
        String merchantCity,
        String merchantZip,
        String cardNum,
        String origTs,
        String procTs,
        String rawRecord
) {

    public static final int RECORD_LENGTH = 350;

    /**
     * Returns the exact 350-character fixed-width {@code DALYTRAN-RECORD} image used when
     * writing {@code DALYREJS} reject output ({@code REJECT-TRAN-DATA PIC X(350)}).
     */
    public String toFixedWidth350() {
        if (rawRecord != null && !rawRecord.isEmpty()) {
            return CobolFormatUtil.padRight(rawRecord, RECORD_LENGTH);
        }
        StringBuilder sb = new StringBuilder(RECORD_LENGTH);
        sb.append(CobolFormatUtil.padRight(tranId, 16));
        sb.append(CobolFormatUtil.padRight(tranTypeCd, 2));
        sb.append(CobolFormatUtil.padLeftZero(tranCatCd, 4));
        sb.append(CobolFormatUtil.padRight(tranSource, 10));
        sb.append(CobolFormatUtil.padRight(tranDesc, 100));
        sb.append(CobolFormatUtil.formatZonedDecimal(tranAmt, 11, 2));
        sb.append(merchantId == null ? " ".repeat(9) : CobolFormatUtil.padLeftZero(merchantId, 9));
        sb.append(CobolFormatUtil.padRight(merchantName, 50));
        sb.append(CobolFormatUtil.padRight(merchantCity, 50));
        sb.append(CobolFormatUtil.padRight(merchantZip, 10));
        sb.append(CobolFormatUtil.padRight(cardNum, 16));
        sb.append(CobolFormatUtil.padRight(origTs, 26));
        sb.append(CobolFormatUtil.padRight(procTs, 26));
        sb.append(" ".repeat(20));
        return CobolFormatUtil.padRight(sb.toString(), RECORD_LENGTH);
    }

    /**
     * Returns {@code DALYTRAN-ORIG-TS (1:10)} (YYYY-MM-DD) for expiration checks.
     */
    public String origDate() {
        if (origTs == null || origTs.length() < 10) {
            return origTs == null ? "" : origTs;
        }
        return origTs.substring(0, 10);
    }
}
