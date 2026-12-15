package com.carddemo.batch.io;

import static org.assertj.core.api.Assertions.assertThat;

import com.carddemo.shared.entity.Account;
import com.carddemo.shared.entity.Transaction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class BranchExportImportIntegrationTest {

    @Autowired private BranchExportService branchExportService;
    @Autowired private BranchImportService branchImportService;

    @Test
    void cbexportAndCbimportRoundTripAllSeededRecordsWithExactParity(@TempDir Path tempDir) throws Exception {
        Path exportFile = tempDir.resolve("export.data");
        LocalDateTime fixedTime = LocalDateTime.of(2025, 10, 16, 14, 7, 18);

        BranchExportService.ExportResult exportResult = branchExportService.execute(
                exportFile, fixedTime, BranchExportService.DEFAULT_BRANCH_ID, BranchExportService.DEFAULT_REGION_CODE);

        assertThat(exportResult.exportDate()).isEqualTo("2025-10-16");
        assertThat(exportResult.exportTime()).isEqualTo("14:07:18");
        assertThat(exportResult.formattedTimestamp()).isEqualTo("2025-10-16 14:07:18.00    ");
        assertThat(exportResult.customersExported()).isEqualTo(50);
        assertThat(exportResult.accountsExported()).isEqualTo(50);
        assertThat(exportResult.xrefsExported()).isEqualTo(50);
        assertThat(exportResult.transactionsExported()).isEqualTo(300);
        assertThat(exportResult.cardsExported()).isEqualTo(50);
        assertThat(exportResult.totalRecordsExported()).isEqualTo(500);
        assertThat(Files.size(exportFile)).isEqualTo(500L * BranchExportService.EXPORT_RECLEN);

        // Verify record type order C -> A -> X -> T -> D and sequence numbering 1..500
        assertThat(exportResult.records().get(0).recordType()).isEqualTo("C");
        assertThat(exportResult.records().get(0).sequenceNum()).isEqualTo(1L);
        assertThat(exportResult.records().get(50).recordType()).isEqualTo("A");
        assertThat(exportResult.records().get(100).recordType()).isEqualTo("X");
        assertThat(exportResult.records().get(150).recordType()).isEqualTo("T");
        assertThat(exportResult.records().get(450).recordType()).isEqualTo("D");
        assertThat(exportResult.records().get(499).sequenceNum()).isEqualTo(500L);

        // Run CBIMPORT splitting into normalized output files
        BranchImportService.ImportOutputPaths paths = new BranchImportService.ImportOutputPaths(
                tempDir.resolve("custout.txt"),
                tempDir.resolve("acctout.txt"),
                tempDir.resolve("xrefout.txt"),
                tempDir.resolve("trnxout.txt"),
                tempDir.resolve("cardout.txt"),
                tempDir.resolve("errout.txt")
        );

        BranchImportService.ImportResult importResult = branchImportService.execute(exportFile, paths, true);

        assertThat(importResult.totalRecordsRead()).isEqualTo(500);
        assertThat(importResult.customersImported()).isEqualTo(50);
        assertThat(importResult.accountsImported()).isEqualTo(50);
        assertThat(importResult.xrefsImported()).isEqualTo(50);
        assertThat(importResult.transactionsImported()).isEqualTo(300);
        assertThat(importResult.cardsImported()).isEqualTo(50);
        assertThat(importResult.errorsWritten()).isZero();
        assertThat(importResult.unknownRecordTypes()).isZero();

        // Spot-check exact BigDecimal & field parity after binary COMP/COMP-3/zoned round-trip
        Account acct1 = importResult.accounts().stream()
                .filter(a -> a.getAcctId().equals(1L))
                .findFirst().orElseThrow();
        assertThat(acct1.getCurrBal()).isEqualByComparingTo("194.00");
        assertThat(acct1.getCreditLimit()).isEqualByComparingTo("2020.00");
        assertThat(acct1.getGroupId()).isEqualTo("A000000000");

        Transaction negTran = importResult.transactions().stream()
                .filter(t -> "0000000001774260".equals(t.getTranId()))
                .findFirst().orElseThrow();
        assertThat(negTran.getTranAmt()).isEqualByComparingTo("-919.00");

        Transaction posTran = importResult.transactions().stream()
                .filter(t -> "0000000000683580".equals(t.getTranId()))
                .findFirst().orElseThrow();
        assertThat(posTran.getTranAmt()).isEqualByComparingTo("504.77");

        // Verify normalized fixed-width files on disk
        assertThat(Files.readAllLines(paths.customerOut(), StandardCharsets.ISO_8859_1))
                .hasSize(50).allSatisfy(line -> assertThat(line).hasSize(500));
        assertThat(Files.readAllLines(paths.accountOut(), StandardCharsets.ISO_8859_1))
                .hasSize(50).allSatisfy(line -> assertThat(line).hasSize(300));
        assertThat(Files.readAllLines(paths.xrefOut(), StandardCharsets.ISO_8859_1))
                .hasSize(50).allSatisfy(line -> assertThat(line).hasSize(50));
        assertThat(Files.readAllLines(paths.transactionOut(), StandardCharsets.ISO_8859_1))
                .hasSize(300).allSatisfy(line -> assertThat(line).hasSize(350));
        assertThat(Files.readAllLines(paths.cardOut(), StandardCharsets.ISO_8859_1))
                .hasSize(50).allSatisfy(line -> assertThat(line).hasSize(150));
        assertThat(Files.readAllLines(paths.errorOut(), StandardCharsets.ISO_8859_1)).isEmpty();
    }

    @Test
    void cbimportLogsUnknownRecordTypesToErrorOutput() {
        byte[] unknown = CobolFormatUtil.blankRecord(BranchExportService.EXPORT_RECLEN);
        CobolFormatUtil.writeAscii(unknown, 0, "Z", 1);
        CobolFormatUtil.writeBytes(unknown, 27, CobolFormatUtil.encodeComp(42L, 4));

        List<byte[]> records = new ArrayList<>();
        records.add(unknown);

        BranchImportService.ImportResult result = branchImportService.execute(
                records, BranchImportService.ImportOutputPaths.none(), false, LocalDateTime.of(2025, 10, 16, 12, 0, 0));

        assertThat(result.totalRecordsRead()).isEqualTo(1);
        assertThat(result.unknownRecordTypes()).isEqualTo(1);
        assertThat(result.errorsWritten()).isEqualTo(1);
        assertThat(result.errorRecords()).hasSize(1);
        String err = result.errorRecords().get(0);
        assertThat(err).hasSize(BranchImportService.ERROR_RECLEN);
        assertThat(err).contains("|Z|0000042|Unknown record type encountered");
    }
}
