package com.carddemo.batch.interest;

import com.carddemo.shared.entity.Transaction;
import java.math.BigDecimal;
import java.util.List;

/**
 * Summary output of a CBACT04C monthly interest calculation batch run.
 */
public record InterestCalculationResult(
        String parmDate,
        int recordsRead,
        int accountsUpdated,
        int transactionsGenerated,
        int defaultGroupFallbacks,
        BigDecimal totalInterestPosted,
        List<Transaction> generatedTransactions,
        List<AccountInterestSummary> accountUpdates
) {
    public record AccountInterestSummary(
            Long acctId,
            BigDecimal previousBalance,
            BigDecimal interestAdded,
            BigDecimal newBalance,
            BigDecimal previousCycCredit,
            BigDecimal previousCycDebit
    ) {
    }
}
