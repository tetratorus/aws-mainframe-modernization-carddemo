package com.carddemo.batch.interest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.carddemo.shared.entity.Account;
import com.carddemo.shared.entity.Transaction;
import com.carddemo.shared.entity.TransactionCategoryBalance;
import com.carddemo.shared.entity.TransactionCategoryBalanceId;
import com.carddemo.shared.repository.AccountRepository;
import com.carddemo.shared.repository.CardXrefRepository;
import com.carddemo.shared.repository.DisclosureGroupRepository;
import com.carddemo.shared.repository.TransactionCategoryBalanceRepository;
import com.carddemo.shared.repository.TransactionRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class InterestCalculationServiceIntegrationTest {

    @Autowired private TransactionCategoryBalanceRepository tcatBalRepository;
    @Autowired private AccountRepository accountRepository;
    @Autowired private CardXrefRepository cardXrefRepository;
    @Autowired private DisclosureGroupRepository disclosureGroupRepository;
    @Autowired private TransactionRepository transactionRepository;

    private InterestCalculationService fixedClockService() {
        Clock fixedClock = Clock.fixed(Instant.parse("2022-07-18T12:34:56.780Z"), ZoneOffset.UTC);
        return new InterestCalculationService(
                tcatBalRepository,
                accountRepository,
                cardXrefRepository,
                disclosureGroupRepository,
                transactionRepository,
                fixedClock
        );
    }

    @Test
    void runsCbact04cAgainstSeedDataWithExactTransactionFields() {
        InterestCalculationService service = fixedClockService();

        InterestCalculationResult result = service.calculateInterest("2022071800");

        // All 50 seed TCATBALF rows (acct 1..50, type 01, cat 0001) have rate 15.00% and balance 0.00
        assertThat(result.parmDate()).isEqualTo("2022071800");
        assertThat(result.recordsRead()).isEqualTo(50);
        assertThat(result.accountsUpdated()).isEqualTo(50);
        assertThat(result.transactionsGenerated()).isEqualTo(50);
        assertThat(result.defaultGroupFallbacks()).isEqualTo(0);
        assertThat(result.totalInterestPosted()).isEqualByComparingTo("0.00");

        Transaction firstTx = result.generatedTransactions().get(0);
        assertThat(firstTx.getTranId()).isEqualTo("2022071800000001");
        assertThat(firstTx.getTranTypeCd()).isEqualTo("01");
        assertThat(firstTx.getTranCatCd()).isEqualTo(5);
        assertThat(firstTx.getTranSource()).isEqualTo("System");
        assertThat(firstTx.getTranDesc()).isEqualTo("Int. for a/c 00000000001");
        assertThat(firstTx.getTranAmt()).isEqualByComparingTo("0.00");
        assertThat(firstTx.getMerchantId()).isEqualTo(0L);
        assertThat(firstTx.getOrigTs()).isEqualTo("2022-07-18-12.34.56.780000");
        assertThat(firstTx.getProcTs()).isEqualTo("2022-07-18-12.34.56.780000");

        Transaction lastTx = result.generatedTransactions().get(49);
        assertThat(lastTx.getTranId()).isEqualTo("2022071800000050");
        assertThat(lastTx.getTranDesc()).isEqualTo("Int. for a/c 00000000050");

        // Persisted into transactions table (300 seed + 50 system interest transactions)
        assertThat(transactionRepository.count()).isEqualTo(350);
    }

    @Test
    void computesExactTruncatedInterestResetsCycleBalancesAndUsesDefaultGroupFallback() {
        // Account 1: initial curr_bal=194.00, set non-zero cycle credit/debit and two interest-bearing
        // categories + one zero-rate category (02/0001 has int_rate = 0.00 in discgrp.txt)
        Account acct1 = accountRepository.findById(1L).orElseThrow();
        acct1.setCurrCycCredit(new BigDecimal("250.00"));
        acct1.setCurrCycDebit(new BigDecimal("444.00"));
        accountRepository.save(acct1);

        // Update 1/01/0001 balance to 194.00 (rate 15.00% -> 194*15/1200 = 2.425 -> truncated 2.42)
        TransactionCategoryBalance bal1 = tcatBalRepository
                .findById(new TransactionCategoryBalanceId(1L, "01", 1))
                .orElseThrow();
        bal1.setBalance(new BigDecimal("194.00"));
        tcatBalRepository.save(bal1);

        // Add 1/01/0002 balance 333.33 (rate 25.00% -> 333.33*25/1200 = 6.944375 -> truncated 6.94)
        tcatBalRepository.save(new TransactionCategoryBalance(
                new TransactionCategoryBalanceId(1L, "01", 2),
                new BigDecimal("333.33")
        ));

        // Add 1/02/0001 balance 500.00 (rate 0.00% -> skipped, no transaction emitted)
        tcatBalRepository.save(new TransactionCategoryBalance(
                new TransactionCategoryBalanceId(1L, "02", 1),
                new BigDecimal("500.00")
        ));

        // Account 2: assign custom groupId not in DISCGRP to exercise DEFAULT fallback (rate 15.00%)
        Account acct2 = accountRepository.findById(2L).orElseThrow();
        acct2.setGroupId("CUSTOM9999");
        acct2.setCurrCycCredit(new BigDecimal("10.00"));
        acct2.setCurrCycDebit(new BigDecimal("20.00"));
        accountRepository.save(acct2);

        TransactionCategoryBalance bal2 = tcatBalRepository
                .findById(new TransactionCategoryBalanceId(2L, "01", 1))
                .orElseThrow();
        bal2.setBalance(new BigDecimal("1000.00")); // 1000*15/1200 = 12.50
        tcatBalRepository.save(bal2);

        InterestCalculationResult result = fixedClockService().calculateInterest("2022071800");

        // 50 seed + 2 added = 52 TCATBALF records; 51 interest-bearing (1 zero-rate skipped)
        assertThat(result.recordsRead()).isEqualTo(52);
        assertThat(result.accountsUpdated()).isEqualTo(50);
        assertThat(result.transactionsGenerated()).isEqualTo(51);
        assertThat(result.defaultGroupFallbacks()).isEqualTo(1);
        // Total interest = 2.42 + 6.94 + 12.50 = 21.86
        assertThat(result.totalInterestPosted()).isEqualByComparingTo("21.86");

        // Verify Account 1 updated: 194.00 + (2.42 + 6.94) = 203.36, cycle credit/debit reset to 0.00
        Account updatedAcct1 = accountRepository.findById(1L).orElseThrow();
        assertThat(updatedAcct1.getCurrBal()).isEqualByComparingTo("203.36");
        assertThat(updatedAcct1.getCurrCycCredit()).isEqualByComparingTo("0.00");
        assertThat(updatedAcct1.getCurrCycDebit()).isEqualByComparingTo("0.00");

        // Verify Account 2 updated via DEFAULT group: 158.00 + 12.50 = 170.50, cycle reset to 0.00
        Account updatedAcct2 = accountRepository.findById(2L).orElseThrow();
        assertThat(updatedAcct2.getCurrBal()).isEqualByComparingTo("170.50");
        assertThat(updatedAcct2.getCurrCycCredit()).isEqualByComparingTo("0.00");
        assertThat(updatedAcct2.getCurrCycDebit()).isEqualByComparingTo("0.00");

        // Verify generated transactions for Account 1 (2 transactions, none for 02/0001)
        assertThat(result.generatedTransactions().get(0).getTranAmt()).isEqualByComparingTo("2.42");
        assertThat(result.generatedTransactions().get(1).getTranAmt()).isEqualByComparingTo("6.94");
        assertThat(result.generatedTransactions().get(2).getTranAmt()).isEqualByComparingTo("12.50");
    }

    @Test
    void abendsWithCode999WhenDefaultDisclosureGroupIsMissing() {
        // Add a TCATBALF record whose (typeCd, catCd) does not exist in DISCGRP or DEFAULT
        tcatBalRepository.save(new TransactionCategoryBalance(
                new TransactionCategoryBalanceId(1L, "99", 9999),
                new BigDecimal("100.00")
        ));

        assertThatThrownBy(() -> fixedClockService().calculateInterest("2022071800"))
                .isInstanceOf(BatchAbendException.class)
                .satisfies(ex -> {
                    BatchAbendException abend = (BatchAbendException) ex;
                    assertThat(abend.getAbendCode()).isEqualTo(999);
                    assertThat(abend.getFileStatus()).isEqualTo("23");
                });
    }

    @Test
    void abendsWithCode999WhenAccountIsMissing() {
        tcatBalRepository.save(new TransactionCategoryBalance(
                new TransactionCategoryBalanceId(99999999999L, "01", 1),
                new BigDecimal("100.00")
        ));

        assertThatThrownBy(() -> fixedClockService().calculateInterest("2022071800"))
                .isInstanceOf(BatchAbendException.class)
                .satisfies(ex -> {
                    BatchAbendException abend = (BatchAbendException) ex;
                    assertThat(abend.getAbendCode()).isEqualTo(999);
                    assertThat(abend.getFileStatus()).isEqualTo("23");
                });
    }
}
