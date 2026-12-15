package com.carddemo.batch.io;

import com.carddemo.shared.entity.Transaction;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * Orchestrates the full CardDemo nightly batch chain equivalent to {@code scripts/run_full_batch.sh},
 * replacing JCL job sequencing, {@code PGM=SORT}, and {@code PGM=IDCAMS} steps.
 */
public interface BatchChainService {

    String STEP_CLOSEFIL = "CLOSEFIL";
    String STEP_DATA_REFRESH = "DATA_REFRESH";
    String STEP_POSTTRAN = "POSTTRAN";
    String STEP_INTCALC = "INTCALC";
    String STEP_TRANBKP = "TRANBKP";
    String STEP_COMBTRAN = "COMBTRAN";
    String STEP_TRANIDX = "TRANIDX";
    String STEP_OPENFIL = "OPENFIL";

    record BatchChainRequest(
            Path workingDirectory,
            boolean refreshSeedData,
            boolean replaceTransactionsOnCombine,
            List<Transaction> initialSystemTransactions,
            Map<String, BatchStep> stepOverrides
    ) {
        public static BatchChainRequest defaults() {
            return new BatchChainRequest(null, false, false, List.of(), Map.of());
        }
    }

    record BatchChainResult(
            boolean success,
            List<BatchStep.StepOutcome> stepOutcomes,
            int totalTransactionsAfterCombine,
            int alternateIndexKeyCount
    ) {
    }

    List<String> getDefaultStepOrder();

    BatchChainResult runFullBatchChain(BatchChainRequest request);
}
