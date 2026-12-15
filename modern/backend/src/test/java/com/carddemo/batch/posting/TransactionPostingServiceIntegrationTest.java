package com.carddemo.batch.posting;

import static org.assertj.core.api.Assertions.assertThat;

import com.carddemo.shared.entity.Account;
import com.carddemo.shared.entity.CardXref;
import com.carddemo.shared.entity.Transaction;
import com.carddemo.shared.entity.TransactionCategoryBalance;
import com.carddemo.shared.entity.TransactionCategoryBalanceId;
import com.carddemo.shared.repository.AccountRepository;
import com.carddemo.shared.repository.CardXrefRepository;
import com.carddemo.shared.repository.TransactionCategoryBalanceRepository;
import com.carddemo.shared.repository.TransactionRepository;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class TransactionPostingServiceIntegrationTest {

    private static final Clock FIXED_CLOCK =
            Clock.fixed(Instant.parse("2022-07-06T12:34:56.78Z"), ZoneOffset.UTC);

    @Autowired
    private TransactionPostingService postingService;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private CardXrefRepository cardXrefRepository;

    @Autowired
    private TransactionCategoryBalanceRepository tcatBalRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    @Test
    void postsRealDailyTranSeedFileWithExactCobolParity(@TempDir Path tempDir) throws Exception {
        Path dalytranFile = Path.of("../../app/data/ASCII/dailytran.txt").toAbsolutePath().normalize();
        Path rejectFile = tempDir.resolve("dalyrejs.txt");

        // Record initial state of account 1 (card 4859452612877065) before posting
        CardXref firstXref = cardXrefRepository.findById("4859452612877065").orElseThrow();
        Account beforeAcct = accountRepository.findById(firstXref.getAcctId()).orElseThrow();
        BigDecimal beforeBal = beforeAcct.getCurrBal();
        BigDecimal beforeCredit = beforeAcct.getCurrCycCredit();
        BigDecimal beforeDebit = beforeAcct.getCurrCycDebit();

        TransactionPostingService.PostingResult result =
                postingService.postFile(dalytranFile, rejectFile, FIXED_CLOCK);

        assertThat(result.transactionsProcessed()).isEqualTo(300);
        assertThat(result.transactionsPosted() + result.transactionsRejected()).isEqualTo(300);
        assertThat(result.transactionsPosted()).isGreaterThan(0);
        assertThat(result.returnCode()).isEqualTo(result.transactionsRejected() > 0 ? 4 : 0);

        // Verify reject file lines match LRECL=430
        List<String> rejectLines = Files.readAllLines(rejectFile, StandardCharsets.ISO_8859_1);
        assertThat(rejectLines).hasSize(result.transactionsRejected());
        for (String line : rejectLines) {
            assertThat(line).hasSize(TransactionPostingService.REJECT_RECORD_LENGTH);
        }

        // Verify posted transaction has DB2 formatted procTs
        String firstPostedId = result.postedTransactionIds().get(0);
        Transaction posted = transactionRepository.findById(firstPostedId).orElseThrow();
        assertThat(posted.getProcTs()).isEqualTo("2022-07-06-12.34.56.780000");

        // Verify account balances changed by exact sum of posted transactions for that card
        List<DailyTransactionRecord> allRecords = DailyTransactionFileParser.parseFile(dalytranFile);
        BigDecimal expectedDeltaBal = BigDecimal.ZERO;
        BigDecimal expectedDeltaCredit = BigDecimal.ZERO;
        BigDecimal expectedDeltaDebit = BigDecimal.ZERO;
        for (DailyTransactionRecord r : allRecords) {
            if (r.cardNum().equals(firstXref.getCardNum())
                    && result.postedTransactionIds().contains(r.tranId())) {
                expectedDeltaBal = expectedDeltaBal.add(r.tranAmt());
                if (r.tranAmt().compareTo(BigDecimal.ZERO) >= 0) {
                    expectedDeltaCredit = expectedDeltaCredit.add(r.tranAmt());
                } else {
                    expectedDeltaDebit = expectedDeltaDebit.add(r.tranAmt());
                }
            }
        }
        Account afterAcct = accountRepository.findById(firstXref.getAcctId()).orElseThrow();
        assertThat(afterAcct.getCurrBal()).isEqualByComparingTo(beforeBal.add(expectedDeltaBal));
        assertThat(afterAcct.getCurrCycCredit()).isEqualByComparingTo(beforeCredit.add(expectedDeltaCredit));
        assertThat(afterAcct.getCurrCycDebit()).isEqualByComparingTo(beforeDebit.add(expectedDeltaDebit));
    }

    @Test
    void enforcesAllValidationRejectCodesAndPrecedence() {
        // Card with missing account (code 101)
        cardXrefRepository.save(new CardXref("9000000000000101", 900000101L, 90000000101L));

        // Controlled test account for 102, 103, and combined 102+103
        Account acct = new Account();
        acct.setAcctId(90000000200L);
        acct.setActiveStatus("Y");
        acct.setCurrBal(new BigDecimal("100.00"));
        acct.setCreditLimit(new BigDecimal("500.00"));
        acct.setCashCreditLimit(new BigDecimal("100.00"));
        acct.setOpenDate("2020-01-01");
        acct.setExpirationDate("2022-06-15");
        acct.setReissueDate("2022-06-15");
        acct.setCurrCycCredit(new BigDecimal("400.00"));
        acct.setCurrCycDebit(new BigDecimal("-50.00")); // WS-TEMP-BAL base = 400 - (-50) = 450
        acct.setAddrZip("10001");
        acct.setGroupId("A000000000");
        accountRepository.save(acct);
        cardXrefRepository.save(new CardXref("9000000000000200", 900000200L, 90000000200L));

        // 100: invalid card
        DailyTransactionRecord r100 = makeRecord("TX-REJ-100", "9999999999999100", "10.00", "2022-06-10 10:00:00.000000");
        // 101: account not found
        DailyTransactionRecord r101 = makeRecord("TX-REJ-101", "9000000000000101", "10.00", "2022-06-10 10:00:00.000000");
        // 102: overlimit (450 + 50.01 = 500.01 > 500.00)
        DailyTransactionRecord r102 = makeRecord("TX-REJ-102", "9000000000000200", "50.01", "2022-06-10 10:00:00.000000");
        // 103: expired (origDate 2022-06-16 > expirationDate 2022-06-15)
        DailyTransactionRecord r103 = makeRecord("TX-REJ-103", "9000000000000200", "10.00", "2022-06-16 10:00:00.000000");
        // Both 102 and 103 fail -> COBOL overwrites with 103
        DailyTransactionRecord rBoth = makeRecord("TX-REJ-BOTH", "9000000000000200", "999.99", "2022-06-16 10:00:00.000000");

        TransactionPostingService.PostingResult result =
                postingService.postTransactions(List.of(r100, r101, r102, r103, rBoth), FIXED_CLOCK);

        assertThat(result.transactionsProcessed()).isEqualTo(5);
        assertThat(result.transactionsPosted()).isZero();
        assertThat(result.transactionsRejected()).isEqualTo(5);
        assertThat(result.returnCode()).isEqualTo(4);

        assertThat(result.rejectedTransactions().get(0).reasonCode()).isEqualTo(100);
        assertThat(result.rejectedTransactions().get(0).reasonDescription()).isEqualTo("INVALID CARD NUMBER FOUND");
        assertThat(result.rejectedTransactions().get(0).formattedRejectLine()).hasSize(430);
        assertThat(result.rejectedTransactions().get(0).formattedRejectLine().substring(350, 354)).isEqualTo("0100");

        assertThat(result.rejectedTransactions().get(1).reasonCode()).isEqualTo(101);
        assertThat(result.rejectedTransactions().get(1).reasonDescription()).isEqualTo("ACCOUNT RECORD NOT FOUND");

        assertThat(result.rejectedTransactions().get(2).reasonCode()).isEqualTo(102);
        assertThat(result.rejectedTransactions().get(2).reasonDescription()).isEqualTo("OVERLIMIT TRANSACTION");

        assertThat(result.rejectedTransactions().get(3).reasonCode()).isEqualTo(103);
        assertThat(result.rejectedTransactions().get(3).reasonDescription())
                .isEqualTo("TRANSACTION RECEIVED AFTER ACCT EXPIRATION");

        assertThat(result.rejectedTransactions().get(4).reasonCode()).isEqualTo(103);
    }

    @Test
    void updatesPositiveCreditNegativeDebitAndCreatesOrUpdatesTcatBal() {
        Account acct = new Account();
        acct.setAcctId(90000000300L);
        acct.setActiveStatus("Y");
        acct.setCurrBal(new BigDecimal("100.00"));
        acct.setCreditLimit(new BigDecimal("5000.00"));
        acct.setCashCreditLimit(new BigDecimal("1000.00"));
        acct.setOpenDate("2020-01-01");
        acct.setExpirationDate("2025-12-31");
        acct.setReissueDate("2025-12-31");
        acct.setCurrCycCredit(new BigDecimal("200.00"));
        acct.setCurrCycDebit(new BigDecimal("-25.00"));
        acct.setAddrZip("10001");
        acct.setGroupId("A000000000");
        accountRepository.save(acct);
        cardXrefRepository.save(new CardXref("9000000000000300", 900000300L, 90000000300L));

        DailyTransactionRecord pos1 = makeRecord("TX-POS-001", "9000000000000300", "125.50", "2022-06-10 10:00:00.000000");
        DailyTransactionRecord pos2 = makeRecord("TX-POS-002", "9000000000000300", "74.50", "2022-06-10 11:00:00.000000");
        DailyTransactionRecord neg1 = new DailyTransactionRecord(
                "TX-NEG-003", "03", 1, "OPERATOR", "Refund",
                new BigDecimal("-40.25"), 1L, "Merch", "City", "10001",
                "9000000000000300", "2022-06-10 12:00:00.000000", "", null);

        TransactionPostingService.PostingResult result =
                postingService.postTransactions(List.of(pos1, pos2, neg1), FIXED_CLOCK);

        assertThat(result.transactionsPosted()).isEqualTo(3);
        assertThat(result.transactionsRejected()).isZero();
        assertThat(result.returnCode()).isZero();

        Account updated = accountRepository.findById(90000000300L).orElseThrow();
        // currBal = 100.00 + 125.50 + 74.50 - 40.25 = 259.75
        assertThat(updated.getCurrBal()).isEqualByComparingTo(new BigDecimal("259.75"));
        // currCycCredit = 200.00 + 125.50 + 74.50 = 400.00
        assertThat(updated.getCurrCycCredit()).isEqualByComparingTo(new BigDecimal("400.00"));
        // currCycDebit = -25.00 + (-40.25) = -65.25
        assertThat(updated.getCurrCycDebit()).isEqualByComparingTo(new BigDecimal("-65.25"));

        // TCATBAL created on pos1 (125.50) and updated on pos2 (+74.50 = 200.00)
        TransactionCategoryBalance tcat01 = tcatBalRepository
                .findById(new TransactionCategoryBalanceId(90000000300L, "01", 1))
                .orElseThrow();
        assertThat(tcat01.getBalance()).isEqualByComparingTo(new BigDecimal("200.00"));

        // TCATBAL created on neg1 (-40.25)
        TransactionCategoryBalance tcat03 = tcatBalRepository
                .findById(new TransactionCategoryBalanceId(90000000300L, "03", 1))
                .orElseThrow();
        assertThat(tcat03.getBalance()).isEqualByComparingTo(new BigDecimal("-40.25"));
    }

    private static DailyTransactionRecord makeRecord(String tranId, String cardNum, String amt, String origTs) {
        return new DailyTransactionRecord(
                tranId, "01", 1, "POS TERM", "Test purchase",
                new BigDecimal(amt), 800000000L, "Merchant", "City", "10001",
                cardNum, origTs, "", null);
    }
}
