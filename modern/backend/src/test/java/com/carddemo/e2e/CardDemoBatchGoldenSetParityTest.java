package com.carddemo.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import com.carddemo.batch.interest.InterestCalculationResult;
import com.carddemo.batch.interest.InterestCalculationService;
import com.carddemo.batch.interest.StatementGenerationResult;
import com.carddemo.batch.interest.StatementGenerationService;
import com.carddemo.batch.io.BranchExportService;
import com.carddemo.batch.io.BranchImportService;
import com.carddemo.batch.posting.PostingJobRunner;
import com.carddemo.batch.posting.TransactionReportService;
import com.carddemo.shared.entity.Account;
import com.carddemo.shared.entity.Transaction;
import com.carddemo.shared.repository.AccountRepository;
import com.carddemo.shared.repository.TransactionRepository;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * Full chained batch golden-set parity test on {@code app/data/} seed fixtures:
 * {@code CBTRN01C -> CBTRN02C -> CBTRN03C -> CBACT04C -> CBSTM03A/B -> CBEXPORT -> CBIMPORT}.
 * Verifies zero-cent drift and exact COBOL record counts/widths across every stage.
 */
@SpringBootTest
@Transactional
class CardDemoBatchGoldenSetParityTest {

    private static final Clock FIXED_CLOCK =
            Clock.fixed(Instant.parse("2022-07-18T12:00:00.00Z"), ZoneOffset.UTC);

    @Autowired private PostingJobRunner postingJobRunner;
    @Autowired private InterestCalculationService interestCalculationService;
    @Autowired private StatementGenerationService statementGenerationService;
    @Autowired private BranchExportService branchExportService;
    @Autowired private BranchImportService branchImportService;
    @Autowired private AccountRepository accountRepository;
    @Autowired private TransactionRepository transactionRepository;

    @Test
    void fullBatchPipelineMaintainsZeroCentDriftAcrossAllStages(@TempDir Path tempDir) throws Exception {
        // Baseline account balances before batch chain
        BigDecimal initialTotalBalance = sumAllAccountBalances();

        // 1. Posting pipeline: CBTRN01C -> CBTRN02C -> CBTRN03C on app/data/ASCII/dailytran.txt
        Path dailyTranFile = Path.of("../../app/data/ASCII/dailytran.txt").toAbsolutePath().normalize();
        Path rejectFile = tempDir.resolve("dalyrejs.txt");
        Path reportFile = tempDir.resolve("tranrept.txt");

        PostingJobRunner.PostingPipelineResult postingPipeline = postingJobRunner.runPipelineFromFile(
                dailyTranFile,
                "2022-01-01",
                "2022-07-18",
                rejectFile,
                reportFile,
                FIXED_CLOCK
        );

        assertThat(postingPipeline.verification().verifiedCount()).isEqualTo(300);
        assertThat(postingPipeline.posting().transactionsProcessed()).isEqualTo(300);
        assertThat(postingPipeline.posting().transactionsPosted()).isEqualTo(262);
        assertThat(postingPipeline.posting().transactionsRejected()).isEqualTo(38);
        assertThat(postingPipeline.posting().returnCode()).isEqualTo(4);
        assertThat(Files.readAllLines(rejectFile)).hasSize(38)
                .allSatisfy(line -> assertThat(line).hasSize(430));

        BigDecimal postPostingTotalBalance = sumAllAccountBalances();
        BigDecimal postingBalanceDelta = postPostingTotalBalance.subtract(initialTotalBalance);
        TransactionReportService.TransactionReportResult tranReport = postingPipeline.report();
        assertThat(tranReport.transactionsReported()).isEqualTo(262);
        assertThat(tranReport.grandTotal()).isEqualByComparingTo(postingBalanceDelta);
        assertThat(tranReport.lines()).allSatisfy(line -> assertThat(line).hasSize(133));

        // 2. Interest calculation: CBACT04C
        InterestCalculationResult interestResult =
                interestCalculationService.calculateInterest("2022071800");

        assertThat(interestResult.accountsUpdated()).isEqualTo(50);
        assertThat(interestResult.transactionsGenerated()).isGreaterThan(0);

        BigDecimal postInterestTotalBalance = sumAllAccountBalances();
        BigDecimal interestBalanceDelta = postInterestTotalBalance.subtract(postPostingTotalBalance);
        assertThat(interestBalanceDelta).isEqualByComparingTo(interestResult.totalInterestPosted());

        // Every updated account must have cycle credit/debit reset to 0.00
        for (Account acct : accountRepository.findAll()) {
            assertThat(acct.getCurrCycCredit()).isEqualByComparingTo(BigDecimal.ZERO);
            assertThat(acct.getCurrCycDebit()).isEqualByComparingTo(BigDecimal.ZERO);
        }

        // 3. Statement generation: CBSTM03A + CBSTM03B
        StatementGenerationResult stmtResult = statementGenerationService.generateStatements();
        assertThat(stmtResult.statementsGenerated()).isEqualTo(50);
        assertThat(stmtResult.plainTextLines()).isNotEmpty()
                .allSatisfy(line -> assertThat(line).hasSize(80));
        assertThat(stmtResult.htmlLines()).isNotEmpty()
                .allSatisfy(line -> assertThat(line).hasSize(100));

        // Verify zero-cent drift between statement transaction totals and DB transaction totals per card
        Map<String, BigDecimal> dbTxTotalsByCard = transactionRepository.findAll().stream()
                .collect(Collectors.groupingBy(
                        Transaction::getCardNum,
                        Collectors.reducing(BigDecimal.ZERO, Transaction::getTranAmt, BigDecimal::add)));
        for (StatementGenerationResult.CardStatement stmt : stmtResult.statements()) {
            BigDecimal expectedCardTotal = dbTxTotalsByCard.getOrDefault(stmt.cardNum(), BigDecimal.ZERO);
            assertThat(stmt.totalAmount()).isEqualByComparingTo(expectedCardTotal);
        }

        // 4. Branch export -> import round-trip: CBEXPORT -> CBIMPORT
        Path exportFile = tempDir.resolve("branch_export.dat");
        BranchExportService.ExportResult exportResult = branchExportService.execute(
                exportFile, LocalDateTime.of(2022, 7, 18, 12, 0, 0), "0001", "NORTH");

        long dbTxCount = transactionRepository.count();
        assertThat(exportResult.customersExported()).isEqualTo(50);
        assertThat(exportResult.accountsExported()).isEqualTo(50);
        assertThat(exportResult.xrefsExported()).isEqualTo(50);
        assertThat(exportResult.cardsExported()).isEqualTo(50);
        assertThat(exportResult.transactionsExported()).isEqualTo((int) dbTxCount);
        assertThat(Files.size(exportFile))
                .isEqualTo((long) exportResult.totalRecordsExported() * BranchExportService.EXPORT_RECLEN);

        BranchImportService.ImportResult importResult = branchImportService.execute(
                exportFile, BranchImportService.ImportOutputPaths.none(), false);

        assertThat(importResult.errorsWritten()).isZero();
        assertThat(importResult.unknownRecordTypes()).isZero();
        assertThat(importResult.customersImported()).isEqualTo(50);
        assertThat(importResult.accountsImported()).isEqualTo(50);
        assertThat(importResult.xrefsImported()).isEqualTo(50);
        assertThat(importResult.cardsImported()).isEqualTo(50);
        assertThat(importResult.transactionsImported()).isEqualTo((int) dbTxCount);

        // Zero-cent drift across all imported account balances and transaction amounts
        BigDecimal importedTotalBalance = importResult.accounts().stream()
                .map(Account::getCurrBal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(importedTotalBalance).isEqualByComparingTo(postInterestTotalBalance);

        BigDecimal dbTotalTxAmt = transactionRepository.findAll().stream()
                .map(Transaction::getTranAmt)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal importedTotalTxAmt = importResult.transactions().stream()
                .map(Transaction::getTranAmt)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(importedTotalTxAmt).isEqualByComparingTo(dbTotalTxAmt);
    }

    private BigDecimal sumAllAccountBalances() {
        return accountRepository.findAll().stream()
                .map(Account::getCurrBal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
