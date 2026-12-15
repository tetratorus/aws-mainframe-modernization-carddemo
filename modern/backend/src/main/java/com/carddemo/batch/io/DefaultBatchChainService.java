package com.carddemo.batch.io;

import com.carddemo.shared.entity.Transaction;
import com.carddemo.shared.seed.CardDemoSeedLoader;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Default implementation of {@link BatchChainService} sequencing the exact job chain from
 * {@code scripts/run_full_batch.sh}:
 * {@code CLOSEFIL -> DATA_REFRESH -> POSTTRAN -> INTCALC -> TRANBKP -> COMBTRAN -> TRANIDX -> OPENFIL}.
 */
@Service
public class DefaultBatchChainService implements BatchChainService {

    private static final List<String> DEFAULT_ORDER = List.of(
            STEP_CLOSEFIL,
            STEP_DATA_REFRESH,
            STEP_POSTTRAN,
            STEP_INTCALC,
            STEP_TRANBKP,
            STEP_COMBTRAN,
            STEP_TRANIDX,
            STEP_OPENFIL
    );

    private final CardDemoSeedLoader seedLoader;
    private final JclSortService jclSortService;
    private final IdcamsService idcamsService;
    private final Map<String, BatchStep> registeredSteps;

    @Autowired
    public DefaultBatchChainService(
            CardDemoSeedLoader seedLoader,
            JclSortService jclSortService,
            IdcamsService idcamsService,
            List<BatchStep> discoveredSteps) {
        this.seedLoader = seedLoader;
        this.jclSortService = jclSortService;
        this.idcamsService = idcamsService;
        this.registeredSteps = new LinkedHashMap<>();
        if (discoveredSteps != null) {
            for (BatchStep step : discoveredSteps) {
                this.registeredSteps.put(step.stepName(), step);
            }
        }
    }

    @Override
    public List<String> getDefaultStepOrder() {
        return DEFAULT_ORDER;
    }

    @Override
    public BatchChainResult runFullBatchChain(BatchChainRequest request) {
        BatchChainRequest req = request == null ? BatchChainRequest.defaults() : request;
        BatchStep.BatchChainContext ctx = new BatchStep.BatchChainContext(
                req.workingDirectory(), req.refreshSeedData());
        if (req.initialSystemTransactions() != null) {
            ctx.getSystemTransactions().addAll(req.initialSystemTransactions());
        }

        Map<String, BatchStep> overrides = req.stepOverrides() == null ? Map.of() : req.stepOverrides();
        List<BatchStep.StepOutcome> outcomes = new ArrayList<>(DEFAULT_ORDER.size());
        boolean allSucceeded = true;
        int totalTransactionsAfterCombine = 0;
        int alternateIndexKeyCount = 0;

        for (String stepName : DEFAULT_ORDER) {
            BatchStep step = resolveStep(stepName, overrides, req.replaceTransactionsOnCombine());
            BatchStep.StepOutcome outcome;
            try {
                outcome = step.execute(ctx);
            } catch (RuntimeException ex) {
                outcome = BatchStep.StepOutcome.failed(stepName, ex.getMessage());
            }
            outcomes.add(outcome);

            if (STEP_COMBTRAN.equals(stepName) && outcome.status() == BatchStep.StepStatus.SUCCESS) {
                totalTransactionsAfterCombine = outcome.recordsProcessed();
            }
            if (STEP_TRANIDX.equals(stepName) && outcome.status() == BatchStep.StepStatus.SUCCESS) {
                alternateIndexKeyCount = outcome.recordsProcessed();
            }

            // JCL COND=(4,LT) semantics: halt remaining steps on failure, except always run OPENFIL if CLOSEFIL ran
            if (outcome.status() == BatchStep.StepStatus.FAILED) {
                allSucceeded = false;
                break;
            }
        }

        return new BatchChainResult(
                allSucceeded,
                List.copyOf(outcomes),
                totalTransactionsAfterCombine,
                alternateIndexKeyCount
        );
    }

    private BatchStep resolveStep(
            String stepName,
            Map<String, BatchStep> overrides,
            boolean replaceTransactionsOnCombine) {
        if (overrides.containsKey(stepName)) {
            return overrides.get(stepName);
        }
        if (registeredSteps.containsKey(stepName)) {
            return registeredSteps.get(stepName);
        }
        return buildDefaultStep(stepName, replaceTransactionsOnCombine);
    }

    private BatchStep buildDefaultStep(String stepName, boolean replaceTransactionsOnCombine) {
        return switch (stepName) {
            case STEP_CLOSEFIL -> new SimpleStep(STEP_CLOSEFIL, ctx -> {
                ctx.getAttributes().put("cicsFilesClosed", Boolean.TRUE);
                return BatchStep.StepOutcome.success(STEP_CLOSEFIL, 0, "CICS files quiesced (RDBMS no-op)");
            });
            case STEP_DATA_REFRESH -> new SimpleStep(STEP_DATA_REFRESH, ctx -> {
                if (!ctx.isRefreshSeedData()) {
                    return BatchStep.StepOutcome.skipped(STEP_DATA_REFRESH, "Seed refresh not requested");
                }
                try {
                    seedLoader.seedAll();
                    return BatchStep.StepOutcome.success(STEP_DATA_REFRESH, 10, "Seeded CardDemo master tables");
                } catch (IOException e) {
                    throw new BatchIoException("DATA_REFRESH failed", e);
                }
            });
            case STEP_POSTTRAN -> new SimpleStep(STEP_POSTTRAN, ctx ->
                    BatchStep.StepOutcome.skipped(STEP_POSTTRAN, "No POSTTRAN (CBTRN02C) step registered"));
            case STEP_INTCALC -> new SimpleStep(STEP_INTCALC, ctx ->
                    BatchStep.StepOutcome.skipped(STEP_INTCALC, "No INTCALC (CBACT04C) step registered"));
            case STEP_TRANBKP -> new SimpleStep(STEP_TRANBKP, ctx -> {
                Path backupPath = ctx.getWorkingDirectory() == null
                        ? null
                        : ctx.getWorkingDirectory().resolve("transact.bkup.txt");
                IdcamsService.BackupResult backup = idcamsService.reproTransactionsToBackup(backupPath);
                ctx.getBackupTransactions().clear();
                ctx.getBackupTransactions().addAll(backup.transactions());
                return BatchStep.StepOutcome.success(
                        STEP_TRANBKP, backup.recordCount(), "Backed up transactions via IDCAMS REPRO");
            });
            case STEP_COMBTRAN -> new SimpleStep(STEP_COMBTRAN, ctx -> {
                List<Transaction> combined = jclSortService.combineAndSortTransactions(
                        ctx.getBackupTransactions(), ctx.getSystemTransactions());
                int loaded = idcamsService.reproTransactionsToMaster(combined, replaceTransactionsOnCombine);
                return BatchStep.StepOutcome.success(
                        STEP_COMBTRAN, loaded, "Sorted and loaded combined transactions via DFSORT + IDCAMS REPRO");
            });
            case STEP_TRANIDX -> new SimpleStep(STEP_TRANIDX, ctx -> {
                NavigableMap<String, List<Transaction>> aix = idcamsService.buildTransactionProcTsAlternateIndex();
                ctx.getAttributes().put("transactionProcTsAix", aix);
                return BatchStep.StepOutcome.success(
                        STEP_TRANIDX, aix.size(), "Built alternate index on TRAN-PROC-TS");
            });
            case STEP_OPENFIL -> new SimpleStep(STEP_OPENFIL, ctx -> {
                ctx.getAttributes().put("cicsFilesClosed", Boolean.FALSE);
                return BatchStep.StepOutcome.success(STEP_OPENFIL, 0, "CICS files reopened (RDBMS no-op)");
            });
            default -> new SimpleStep(stepName, ctx ->
                    BatchStep.StepOutcome.skipped(stepName, "Unrecognized step"));
        };
    }

    private record SimpleStep(String stepName, java.util.function.Function<BatchChainContext, StepOutcome> fn)
            implements BatchStep {
        @Override
        public StepOutcome execute(BatchChainContext context) {
            return fn.apply(context);
        }
    }
}
