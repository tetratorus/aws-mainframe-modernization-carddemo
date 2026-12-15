package com.carddemo.batch.interest;

import com.carddemo.batch.interest.InterestCalculationResult.AccountInterestSummary;
import com.carddemo.shared.entity.Account;
import com.carddemo.shared.entity.CardXref;
import com.carddemo.shared.entity.DisclosureGroup;
import com.carddemo.shared.entity.DisclosureGroupId;
import com.carddemo.shared.entity.Transaction;
import com.carddemo.shared.entity.TransactionCategoryBalance;
import com.carddemo.shared.repository.AccountRepository;
import com.carddemo.shared.repository.CardXrefRepository;
import com.carddemo.shared.repository.DisclosureGroupRepository;
import com.carddemo.shared.repository.TransactionCategoryBalanceRepository;
import com.carddemo.shared.repository.TransactionRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Port of COBOL batch program {@code CBACT04C.cbl} (JCL {@code INTCALC.jcl} and
 * {@code scripts/run_interest_calc.sh}).
 *
 * <p>Traverses {@code TCATBALF} sequentially in ascending key order
 * {@code (acct_id, type_cd, cat_cd)}, looks up interest rates in {@code DISCGRP}
 * with fallback to {@code DEFAULT}, computes monthly interest with exact COBOL
 * fixed-point truncation toward zero ({@code PIC S9(09)V99} without {@code ROUNDED}),
 * emits system interest transactions ({@code TRAN-TYPE-CD='01'}, {@code TRAN-CAT-CD=5},
 * {@code TRAN-SOURCE='System'}), and updates each account's {@code curr_bal} while
 * resetting {@code curr_cyc_credit} and {@code curr_cyc_debit} to {@code 0.00}.
 */
@Service
public class InterestCalculationService {

    private static final Logger log = LoggerFactory.getLogger(InterestCalculationService.class);
    private static final String DEFAULT_GROUP_ID = "DEFAULT";
    private static final String INTEREST_TRAN_TYPE_CD = "01";
    private static final int INTEREST_TRAN_CAT_CD = 5;
    private static final String INTEREST_TRAN_SOURCE = "System";
    private static final BigDecimal ZERO_2 = BigDecimal.ZERO.setScale(2, RoundingMode.DOWN);

    private final TransactionCategoryBalanceRepository tcatBalRepository;
    private final AccountRepository accountRepository;
    private final CardXrefRepository cardXrefRepository;
    private final DisclosureGroupRepository disclosureGroupRepository;
    private final TransactionRepository transactionRepository;
    private final Clock clock;

    @Autowired
    public InterestCalculationService(
            TransactionCategoryBalanceRepository tcatBalRepository,
            AccountRepository accountRepository,
            CardXrefRepository cardXrefRepository,
            DisclosureGroupRepository disclosureGroupRepository,
            TransactionRepository transactionRepository) {
        this(
                tcatBalRepository,
                accountRepository,
                cardXrefRepository,
                disclosureGroupRepository,
                transactionRepository,
                Clock.systemDefaultZone()
        );
    }

    public InterestCalculationService(
            TransactionCategoryBalanceRepository tcatBalRepository,
            AccountRepository accountRepository,
            CardXrefRepository cardXrefRepository,
            DisclosureGroupRepository disclosureGroupRepository,
            TransactionRepository transactionRepository,
            Clock clock) {
        this.tcatBalRepository = tcatBalRepository;
        this.accountRepository = accountRepository;
        this.cardXrefRepository = cardXrefRepository;
        this.disclosureGroupRepository = disclosureGroupRepository;
        this.transactionRepository = transactionRepository;
        this.clock = clock;
    }

    /**
     * Runs CBACT04C and persists both updated accounts and generated system interest transactions
     * (matching {@code INTCALC.jcl} followed by {@code COMBTRAN.jcl} in {@code scripts/run_interest_calc.sh}).
     */
    @Transactional
    public InterestCalculationResult calculateInterest(String parmDate) {
        return calculateInterest(parmDate, true);
    }

    /**
     * Runs CBACT04C with control over whether generated {@code SYSTRAN} transactions are persisted
     * directly into the {@code transactions} table.
     */
    @Transactional
    public InterestCalculationResult calculateInterest(String parmDate, boolean persistTransactions) {
        String normalizedParmDate = CobolFormattingUtil.padRight(parmDate, 10);
        log.info("START OF EXECUTION OF PROGRAM CBACT04C (PARM-DATE={})", normalizedParmDate);

        // Sequential KSDS traversal ordered by FD-TRAN-CAT-KEY: (acct_id, type_cd, cat_cd)
        List<TransactionCategoryBalance> balances = tcatBalRepository.findAll().stream()
                .sorted(Comparator
                        .comparing((TransactionCategoryBalance b) -> b.getId().getAcctId())
                        .thenComparing(b -> b.getId().getTypeCd())
                        .thenComparing(b -> b.getId().getCatCd()))
                .toList();

        int recordCount = 0;
        int tranIdSuffix = 0;
        int defaultGroupFallbacks = 0;
        boolean firstTime = true;
        Long lastAcctId = null;
        Account currentAccount = null;
        CardXref currentXref = null;
        BigDecimal wsTotalInt = ZERO_2;
        BigDecimal grandTotalInt = ZERO_2;

        List<Transaction> generatedTransactions = new ArrayList<>();
        List<AccountInterestSummary> accountUpdates = new ArrayList<>();

        for (TransactionCategoryBalance tcatBal : balances) {
            recordCount++;
            Long acctId = tcatBal.getId().getAcctId();

            if (!acctId.equals(lastAcctId)) {
                if (!firstTime) {
                    accountUpdates.add(updateAccount(currentAccount, wsTotalInt));
                    grandTotalInt = grandTotalInt.add(wsTotalInt);
                } else {
                    firstTime = false;
                }
                wsTotalInt = ZERO_2;
                lastAcctId = acctId;
                currentAccount = getAccountData(acctId);
                currentXref = getXrefData(acctId);
            }

            RateLookup rateLookup = getInterestRate(
                    currentAccount.getGroupId(),
                    tcatBal.getId().getTypeCd(),
                    tcatBal.getId().getCatCd()
            );
            if (rateLookup.usedDefaultFallback()) {
                defaultGroupFallbacks++;
            }

            if (rateLookup.intRate().compareTo(BigDecimal.ZERO) != 0) {
                BigDecimal wsMonthlyInt = CobolFormattingUtil.computeMonthlyInterest(
                        tcatBal.getBalance(),
                        rateLookup.intRate()
                );
                wsTotalInt = wsTotalInt.add(wsMonthlyInt);
                tranIdSuffix++;
                Transaction tx = buildInterestTransaction(
                        normalizedParmDate,
                        tranIdSuffix,
                        currentAccount.getAcctId(),
                        currentXref.getCardNum(),
                        wsMonthlyInt,
                        clock.instant()
                );
                generatedTransactions.add(tx);
                computeFees(currentAccount, tcatBal);
            }
        }

        // Flush final account break (1050-UPDATE-ACCOUNT)
        if (!firstTime && currentAccount != null) {
            accountUpdates.add(updateAccount(currentAccount, wsTotalInt));
            grandTotalInt = grandTotalInt.add(wsTotalInt);
        }

        if (persistTransactions && !generatedTransactions.isEmpty()) {
            transactionRepository.saveAll(generatedTransactions);
        }

        log.info("END OF EXECUTION OF PROGRAM CBACT04C (recordsRead={}, accountsUpdated={}, txGenerated={})",
                recordCount, accountUpdates.size(), generatedTransactions.size());

        return new InterestCalculationResult(
                normalizedParmDate,
                recordCount,
                accountUpdates.size(),
                generatedTransactions.size(),
                defaultGroupFallbacks,
                grandTotalInt,
                List.copyOf(generatedTransactions),
                List.copyOf(accountUpdates)
        );
    }

    /**
     * Paragraph 1050-UPDATE-ACCOUNT:
     * Adds accumulated {@code WS-TOTAL-INT} to {@code ACCT-CURR-BAL} and resets
     * {@code ACCT-CURR-CYC-CREDIT} and {@code ACCT-CURR-CYC-DEBIT} to zero.
     */
    private AccountInterestSummary updateAccount(Account account, BigDecimal totalInterest) {
        BigDecimal prevBal = account.getCurrBal();
        BigDecimal prevCycCredit = account.getCurrCycCredit();
        BigDecimal prevCycDebit = account.getCurrCycDebit();

        BigDecimal newBal = prevBal.add(totalInterest).setScale(2, RoundingMode.DOWN);
        account.setCurrBal(newBal);
        account.setCurrCycCredit(ZERO_2);
        account.setCurrCycDebit(ZERO_2);
        accountRepository.save(account);

        return new AccountInterestSummary(
                account.getAcctId(),
                prevBal,
                totalInterest,
                newBal,
                prevCycCredit,
                prevCycDebit
        );
    }

    /**
     * Paragraph 1100-GET-ACCT-DATA.
     */
    private Account getAccountData(Long acctId) {
        return accountRepository.findById(acctId)
                .orElseThrow(() -> new BatchAbendException(
                        999,
                        "23",
                        "ACCOUNT NOT FOUND: " + CobolFormattingUtil.padLeftZero(acctId, 11)
                ));
    }

    /**
     * Paragraph 1110-GET-XREF-DATA (alternate index lookup by FD-XREF-ACCT-ID).
     */
    private CardXref getXrefData(Long acctId) {
        return cardXrefRepository.findByAcctId(acctId).stream()
                .min(Comparator.comparing(CardXref::getCardNum))
                .orElseThrow(() -> new BatchAbendException(
                        999,
                        "23",
                        "ACCOUNT NOT FOUND IN XREF: " + CobolFormattingUtil.padLeftZero(acctId, 11)
                ));
    }

    /**
     * Paragraphs 1200-GET-INTEREST-RATE and 1200-A-GET-DEFAULT-INT-RATE.
     */
    private RateLookup getInterestRate(String acctGroupId, String typeCd, Integer catCd) {
        String groupId = acctGroupId == null ? "" : acctGroupId.trim();
        Optional<DisclosureGroup> direct = disclosureGroupRepository.findById(
                new DisclosureGroupId(groupId, typeCd, catCd)
        );
        if (direct.isPresent()) {
            return new RateLookup(direct.get().getIntRate(), false);
        }

        // Status '23' -> retry with 'DEFAULT' group
        log.debug("Disclosure group missing for ({}, {}, {}); trying DEFAULT", groupId, typeCd, catCd);
        DisclosureGroup fallback = disclosureGroupRepository.findById(
                new DisclosureGroupId(DEFAULT_GROUP_ID, typeCd, catCd)
        ).orElseThrow(() -> new BatchAbendException(
                999,
                "23",
                String.format("ERROR READING DEFAULT DISCLOSURE GROUP (%s, %s, %04d)", DEFAULT_GROUP_ID, typeCd, catCd)
        ));
        return new RateLookup(fallback.getIntRate(), true);
    }

    /**
     * Paragraph 1300-B-WRITE-TX.
     */
    private Transaction buildInterestTransaction(
            String parmDate10,
            int tranIdSuffix,
            Long acctId,
            String cardNum,
            BigDecimal monthlyInterest,
            Instant now) {
        String db2Timestamp = CobolFormattingUtil.formatDb2Timestamp(now, clock.getZone());

        Transaction tx = new Transaction();
        tx.setTranId(parmDate10 + CobolFormattingUtil.padLeftZero(tranIdSuffix, 6));
        tx.setTranTypeCd(INTEREST_TRAN_TYPE_CD);
        tx.setTranCatCd(INTEREST_TRAN_CAT_CD);
        tx.setTranSource(INTEREST_TRAN_SOURCE);
        tx.setTranDesc("Int. for a/c " + CobolFormattingUtil.padLeftZero(acctId, 11));
        tx.setTranAmt(monthlyInterest);
        tx.setMerchantId(0L);
        tx.setMerchantName("");
        tx.setMerchantCity("");
        tx.setMerchantZip("");
        tx.setCardNum(cardNum);
        tx.setOrigTs(db2Timestamp);
        tx.setProcTs(db2Timestamp);
        return tx;
    }

    /**
     * Paragraph 1400-COMPUTE-FEES (placeholder in CBACT04C.cbl: "To be implemented").
     */
    protected void computeFees(Account account, TransactionCategoryBalance tcatBal) {
        // Intentional no-op matching CBACT04C.cbl paragraph 1400-COMPUTE-FEES.
    }

    private record RateLookup(BigDecimal intRate, boolean usedDefaultFallback) {
    }
}
