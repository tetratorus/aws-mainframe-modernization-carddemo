package com.carddemo.batch.posting;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.carddemo.shared.entity.Transaction;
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
class TransactionReportServiceIntegrationTest {

    private static final Clock FIXED_CLOCK =
            Clock.fixed(Instant.parse("2022-07-06T15:00:00.00Z"), ZoneOffset.UTC);

    @Autowired
    private PostingJobRunner jobRunner;

    @Autowired
    private TransactionReportService reportService;

    @Autowired
    private TransactionRepository transactionRepository;

    @Test
    void runsFullPostingPipelineAndGenerates133ColumnReport(@TempDir Path tempDir) throws Exception {
        Path dalytranFile = Path.of("../../app/data/ASCII/dailytran.txt").toAbsolutePath().normalize();
        Path rejectFile = tempDir.resolve("dalyrejs.txt");
        Path reportFile = tempDir.resolve("tranrept.txt");

        PostingJobRunner.PostingPipelineResult pipeline = jobRunner.runPipelineFromFile(
                dalytranFile,
                "2022-01-01",
                "2022-07-06",
                rejectFile,
                reportFile,
                FIXED_CLOCK
        );

        assertThat(pipeline.verification().verifiedCount()).isEqualTo(300);
        assertThat(pipeline.posting().transactionsPosted()).isGreaterThan(0);

        TransactionReportService.TransactionReportResult report = pipeline.report();
        assertThat(report.transactionsReported()).isEqualTo(pipeline.posting().transactionsPosted());
        assertThat(report.lines()).isNotEmpty();

        // Every line in TRANREPT must be exactly 133 characters (LRECL=133)
        for (String line : report.lines()) {
            assertThat(line).hasSize(TransactionReportService.REPORT_WIDTH);
        }

        // Verify header lines
        assertThat(report.lines().get(0)).startsWith("DALYREPT");
        assertThat(report.lines().get(0)).contains("Daily Transaction Report");
        assertThat(report.lines().get(0)).contains("Date Range: 2022-01-01 to 2022-07-06");
        assertThat(report.lines().get(2)).contains("Transaction ID").contains("Account ID").contains("Amount");
        assertThat(report.lines().get(3)).isEqualTo("-".repeat(133));

        // Verify last line is Grand Total
        assertThat(report.lines().get(report.lines().size() - 1)).startsWith("Grand Total");

        // Verify accounting identities: sum(pageTotals) == sum(accountTotals) == grandTotal == sum(posted tranAmts)
        BigDecimal sumPageTotals = report.pageTotals().stream()
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal sumAccountTotals = report.accountTotals().values().stream()
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal sumPostedAmounts = pipeline.posting().postedTransactionIds().stream()
                .map(id -> transactionRepository.findById(id).orElseThrow().getTranAmt())
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        assertThat(report.grandTotal()).isEqualByComparingTo(sumPostedAmounts);
        assertThat(sumPageTotals).isEqualByComparingTo(report.grandTotal());
        assertThat(sumAccountTotals).isEqualByComparingTo(report.grandTotal());

        // Verify output file matches in-memory lines
        List<String> fileLines = Files.readAllLines(reportFile, StandardCharsets.ISO_8859_1);
        assertThat(fileLines).isEqualTo(report.lines());
    }

    @Test
    void readsDateParmFileAndHandlesEmptyDateRange(@TempDir Path tempDir) throws Exception {
        Path dateParm = tempDir.resolve("dateparm.txt");
        Files.writeString(dateParm, "1999-01-01 1999-12-31\n", StandardCharsets.ISO_8859_1);

        TransactionReportService.TransactionReportResult report =
                reportService.generateReportFromDateParmFile(dateParm, null);

        assertThat(report.startDate()).isEqualTo("1999-01-01");
        assertThat(report.endDate()).isEqualTo("1999-12-31");
        assertThat(report.transactionsReported()).isZero();
        assertThat(report.lines()).isEmpty();
        assertThat(report.grandTotal()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void abendsWithStatus23OnInvalidTransactionTypeLookup() {
        Transaction bad = new Transaction();
        bad.setTranId("TX-BAD-TYPE-0001");
        bad.setTranTypeCd("ZZ");
        bad.setTranCatCd(9999);
        bad.setTranSource("POS TERM");
        bad.setTranDesc("Invalid type");
        bad.setTranAmt(new BigDecimal("10.00"));
        bad.setCardNum("4859452612877065");
        bad.setOrigTs("2022-07-06 10:00:00.000000");
        bad.setProcTs("2022-07-06-15.00.00.000000");
        transactionRepository.save(bad);

        assertThatThrownBy(() -> reportService.generateReport("2022-07-06", "2022-07-06"))
                .isInstanceOf(PostingBatchException.class)
                .hasMessageContaining("INVALID TRANSACTION TYPE : ZZ")
                .extracting("ioStatus", "abendCode")
                .containsExactly("23", 999);
    }
}
