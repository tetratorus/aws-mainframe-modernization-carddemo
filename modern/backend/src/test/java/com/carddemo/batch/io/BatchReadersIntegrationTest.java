package com.carddemo.batch.io;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class BatchReadersIntegrationTest {

    @Autowired private AccountBatchReaderService accountBatchReaderService;
    @Autowired private CardBatchReaderService cardBatchReaderService;
    @Autowired private CardXrefBatchReaderService cardXrefBatchReaderService;
    @Autowired private CustomerBatchReaderService customerBatchReaderService;

    @Test
    void cbact01cReadsAllSeededAccountsAndWritesExactExtractFiles(@TempDir Path tempDir) throws Exception {
        Path outFile = tempDir.resolve("acctdata.pscomp");
        Path arrayFile = tempDir.resolve("acctdata.arryps");
        Path vbrcFile = tempDir.resolve("acctdata.vbps");

        AccountBatchReaderService.AccountExtractResult result =
                accountBatchReaderService.execute(outFile, arrayFile, vbrcFile);

        assertThat(result.recordsRead()).isEqualTo(50);
        assertThat(result.formattedAccountRecords()).hasSize(50);
        assertThat(result.formattedAccountRecords().get(0)).hasSize(300);

        // Verify ascending ACCT-ID order and exact parity on account 1
        AccountBatchReaderService.OutAccountRecord firstOut = result.outRecords().get(0);
        assertThat(firstOut.acctId()).isEqualTo(1L);
        assertThat(firstOut.activeStatus()).isEqualTo("Y");
        assertThat(firstOut.currBal()).isEqualByComparingTo("194.00");
        assertThat(firstOut.creditLimit()).isEqualByComparingTo("2020.00");
        assertThat(firstOut.reissueDateCompact()).isEqualTo("20250520");
        // CBACT01C lines 236-238: zero currCycDebit becomes 2525.00 in COMP-3
        assertThat(firstOut.currCycDebit()).isEqualByComparingTo("2525.00");
        assertThat(firstOut.rawBytes()).hasSize(AccountBatchReaderService.OUTFILE_RECLEN);
        assertThat(CobolFormatUtil.decodeComp3(firstOut.rawBytes(), 90, 7, 2))
                .isEqualByComparingTo("2525.00");
        assertThat(CobolFormatUtil.readAscii(firstOut.rawBytes(), 68, 10)).isEqualTo("20250520  ");

        // Verify ARRYFILE 5-element array matches 1400-POPUL-ARRAY-RECORD
        AccountBatchReaderService.ArrayAccountRecord firstArr = result.arrayRecords().get(0);
        assertThat(firstArr.rawBytes()).hasSize(AccountBatchReaderService.ARRYFILE_RECLEN);
        assertThat(firstArr.entries()).hasSize(5);
        assertThat(firstArr.entries().get(0).currBal()).isEqualByComparingTo("194.00");
        assertThat(firstArr.entries().get(0).currCycDebit()).isEqualByComparingTo("1005.00");
        assertThat(firstArr.entries().get(1).currCycDebit()).isEqualByComparingTo("1525.00");
        assertThat(firstArr.entries().get(2).currBal()).isEqualByComparingTo("-1025.00");
        assertThat(firstArr.entries().get(2).currCycDebit()).isEqualByComparingTo("-2500.00");
        assertThat(firstArr.entries().get(3).currBal()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(firstArr.entries().get(4).currCycDebit()).isEqualByComparingTo(BigDecimal.ZERO);

        // Verify VBRCFILE VB1 (12 chars) and VB2 (39 chars)
        AccountBatchReaderService.VbrcRecordPair firstVbrc = result.vbrcRecords().get(0);
        assertThat(firstVbrc.vb1()).isEqualTo("00000000001Y");
        assertThat(firstVbrc.vb2()).hasSize(AccountBatchReaderService.VB2_RECLEN);
        assertThat(firstVbrc.vb2()).startsWith("00000000001");
        assertThat(firstVbrc.vb2()).endsWith("2025");

        // Verify binary output file sizes on disk
        assertThat(Files.size(outFile)).isEqualTo(50L * AccountBatchReaderService.OUTFILE_RECLEN);
        assertThat(Files.size(arrayFile)).isEqualTo(50L * AccountBatchReaderService.ARRYFILE_RECLEN);
        List<String> vbrcLines = Files.readAllLines(vbrcFile, StandardCharsets.ISO_8859_1);
        assertThat(vbrcLines).hasSize(100);
        assertThat(vbrcLines.get(0)).isEqualTo("00000000001Y");
    }

    @Test
    void cbact02cReadsAllSeededCardsInKeyOrder() {
        CardBatchReaderService.CardReadResult result = cardBatchReaderService.execute();

        assertThat(result.recordsRead()).isEqualTo(50);
        assertThat(result.formattedRecords()).hasSize(50);
        assertThat(result.formattedRecords()).allSatisfy(rec -> assertThat(rec).hasSize(150));
        assertThat(result.displayLines().get(0)).isEqualTo("START OF EXECUTION OF PROGRAM CBACT02C");
        assertThat(result.displayLines().get(result.displayLines().size() - 1))
                .isEqualTo("END OF EXECUTION OF PROGRAM CBACT02C");
        for (int i = 1; i < result.cards().size(); i++) {
            assertThat(result.cards().get(i).getCardNum())
                    .isGreaterThan(result.cards().get(i - 1).getCardNum());
        }
    }

    @Test
    void cbact03cReadsAllSeededCardXrefsInKeyOrder() {
        CardXrefBatchReaderService.CardXrefReadResult result = cardXrefBatchReaderService.execute();

        assertThat(result.recordsRead()).isEqualTo(50);
        assertThat(result.formattedRecords()).hasSize(50);
        assertThat(result.formattedRecords()).allSatisfy(rec -> assertThat(rec).hasSize(50));
        assertThat(result.displayLines().get(0)).isEqualTo("START OF EXECUTION OF PROGRAM CBACT03C");
        for (int i = 1; i < result.xrefs().size(); i++) {
            assertThat(result.xrefs().get(i).getCardNum())
                    .isGreaterThan(result.xrefs().get(i - 1).getCardNum());
        }
    }

    @Test
    void cbcus01cReadsAllSeededCustomersInKeyOrder() {
        CustomerBatchReaderService.CustomerReadResult result = customerBatchReaderService.execute();

        assertThat(result.recordsRead()).isEqualTo(50);
        assertThat(result.formattedRecords()).hasSize(50);
        assertThat(result.formattedRecords()).allSatisfy(rec -> assertThat(rec).hasSize(500));
        assertThat(result.displayLines().get(0)).isEqualTo("START OF EXECUTION OF PROGRAM CBCUS01C");
        for (int i = 1; i < result.customers().size(); i++) {
            assertThat(result.customers().get(i).getCustId())
                    .isGreaterThan(result.customers().get(i - 1).getCustId());
        }
    }
}
