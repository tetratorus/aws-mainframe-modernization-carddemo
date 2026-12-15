package com.carddemo.batch.interest;

import java.math.BigDecimal;
import java.util.List;

/**
 * Output of a {@code CBSTM03A} statement generation run in both 80-column plain-text
 * ({@code STMTFILE}) and 100-column HTML ({@code HTMLFILE}) formats.
 */
public record StatementGenerationResult(
        int statementsGenerated,
        int transactionsIncluded,
        List<String> plainTextLines,
        List<String> htmlLines,
        List<CardStatement> statements
) {
    public String getPlainText() {
        return String.join("\n", plainTextLines);
    }

    public String getHtml() {
        return String.join("\n", htmlLines);
    }

    public record CardStatement(
            String cardNum,
            Long acctId,
            Long custId,
            int transactionCount,
            BigDecimal totalAmount,
            List<String> plainTextLines,
            List<String> htmlLines
    ) {
        public String getPlainText() {
            return String.join("\n", plainTextLines);
        }

        public String getHtml() {
            return String.join("\n", htmlLines);
        }
    }
}
