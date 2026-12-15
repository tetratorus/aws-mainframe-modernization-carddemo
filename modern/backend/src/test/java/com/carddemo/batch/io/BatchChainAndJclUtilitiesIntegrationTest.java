package com.carddemo.batch.io;

import static org.assertj.core.api.Assertions.assertThat;

import com.carddemo.shared.entity.Transaction;
import com.carddemo.shared.repository.TransactionRepository;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
class BatchChainAndJclUtilitiesIntegrationTest {

    @Autowired private JclSortService jclSortService;
    @Autowired private IdcamsService idcamsService;
    @Autowired private BatchChainService batchChainService;
    @Autowired private TransactionRepository transactionRepository;

    @Test
    void jclSortServiceSortsCharacterAndZonedDecimalKeys() {
        List<String> input = List.of(
                "B002" + CobolFormatUtil.formatZonedSigned(new BigDecimal("10.00"), 6, 2),
                "A001" + CobolFormatUtil.formatZonedSigned(new BigDecimal("-5.00"), 6, 2),
                "A001" + CobolFormatUtil.formatZonedSigned(new BigDecimal("25.00"), 6, 2)
        );

        List<String> sorted = jclSortService.sortFixedWidthRecords(input, List.of(
                new JclSortService.SortKey(1, 4, JclSortService.SortType.CH, JclSortService.SortDirection.ASC),
                new JclSortService.SortKey(5, 6, JclSortService.SortType.ZD, JclSortService.SortDirection.DESC)
        ));

        assertThat(sorted).hasSize(3);
        assertThat(sorted.get(0)).startsWith("A001");
        assertThat(CobolFormatUtil.parseZonedSigned(sorted.get(0).substring(4, 10), 2))
                .isEqualByComparingTo("25.00");
        assertThat(CobolFormatUtil.parseZonedSigned(sorted.get(1).substring(4, 10), 2))
                .isEqualByComparingTo("-5.00");
        assertThat(sorted.get(2)).startsWith("B002");
    }

    @Test
    void idcamsBackupAndAlternateIndexMatchSeededTransactions(@TempDir Path tempDir) throws Exception {
        Path bkup = tempDir.resolve("transact.bkup.txt");
        IdcamsService.BackupResult backup = idcamsService.reproTransactionsToBackup(bkup);

        assertThat(backup.recordCount()).isEqualTo(300);
        List<String> lines = Files.readAllLines(bkup, StandardCharsets.ISO_8859_1);
        assertThat(lines).hasSize(300).allSatisfy(l -> assertThat(l).hasSize(350));

        NavigableMap<String, List<Transaction>> aix = idcamsService.buildTransactionProcTsAlternateIndex();
        int totalIndexed = aix.values().stream().mapToInt(List::size).sum();
        assertThat(totalIndexed).isEqualTo(300);
        // Verify keys are sorted ascending by PROC-TS
        String prev = null;
        for (String key : aix.keySet()) {
            if (prev != null) {
                assertThat(key).isGreaterThanOrEqualTo(prev);
            }
            prev = key;
        }
    }

    @Test
    @Transactional
    void batchChainExecutesFullSequenceAndCombinesSystemTransactions(@TempDir Path tempDir) {
        assertThat(batchChainService.getDefaultStepOrder()).containsExactly(
                BatchChainService.STEP_CLOSEFIL,
                BatchChainService.STEP_DATA_REFRESH,
                BatchChainService.STEP_POSTTRAN,
                BatchChainService.STEP_INTCALC,
                BatchChainService.STEP_TRANBKP,
                BatchChainService.STEP_COMBTRAN,
                BatchChainService.STEP_TRANIDX,
                BatchChainService.STEP_OPENFIL
        );

        Transaction sysIntTran = new Transaction();
        sysIntTran.setTranId("9999999999999901");
        sysIntTran.setTranTypeCd("01");
        sysIntTran.setTranCatCd(5);
        sysIntTran.setTranSource("System");
        sysIntTran.setTranDesc("Int. for a/c 00000000001");
        sysIntTran.setTranAmt(new BigDecimal("12.34"));
        sysIntTran.setMerchantId(0L);
        sysIntTran.setCardNum("4000200030004001");
        sysIntTran.setOrigTs("2025-10-16-12.00.00.000000");
        sysIntTran.setProcTs("2025-10-16-12.00.00.000000");

        BatchStep mockIntCalc = new BatchStep() {
            @Override
            public String stepName() {
                return BatchChainService.STEP_INTCALC;
            }

            @Override
            public StepOutcome execute(BatchChainContext context) {
                context.getSystemTransactions().add(sysIntTran);
                return StepOutcome.success(BatchChainService.STEP_INTCALC, 1, "Generated 1 interest transaction");
            }
        };

        BatchChainService.BatchChainRequest req = new BatchChainService.BatchChainRequest(
                tempDir,
                false,
                false,
                List.of(),
                Map.of(BatchChainService.STEP_INTCALC, mockIntCalc)
        );

        BatchChainService.BatchChainResult result = batchChainService.runFullBatchChain(req);

        assertThat(result.success()).isTrue();
        assertThat(result.stepOutcomes()).hasSize(8);
        assertThat(result.totalTransactionsAfterCombine()).isEqualTo(301);
        assertThat(result.alternateIndexKeyCount()).isGreaterThan(0);
        assertThat(transactionRepository.findById("9999999999999901")).isPresent();
        assertThat(tempDir.resolve("transact.bkup.txt")).exists();
    }

    @Test
    void batchChainStopsOnStepFailurePerJclCondSemantics() {
        BatchStep failingPostTran = new BatchStep() {
            @Override
            public String stepName() {
                return BatchChainService.STEP_POSTTRAN;
            }

            @Override
            public StepOutcome execute(BatchChainContext context) {
                throw new BatchIoException("Simulated POSTTRAN abend");
            }
        };

        BatchChainService.BatchChainResult result = batchChainService.runFullBatchChain(
                new BatchChainService.BatchChainRequest(
                        null, false, false, List.of(), Map.of(BatchChainService.STEP_POSTTRAN, failingPostTran)));

        assertThat(result.success()).isFalse();
        assertThat(result.stepOutcomes()).hasSize(3);
        assertThat(result.stepOutcomes().get(2).stepName()).isEqualTo(BatchChainService.STEP_POSTTRAN);
        assertThat(result.stepOutcomes().get(2).status()).isEqualTo(BatchStep.StepStatus.FAILED);
    }
}
