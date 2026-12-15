package com.carddemo.batch.io;

import com.carddemo.shared.entity.Transaction;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Pluggable step interface for {@link BatchChainService}.
 * Sibling batch modules (e.g., {@code POSTTRAN} / {@code CBTRN02C} and {@code INTCALC} / {@code CBACT04C})
 * can expose Spring beans implementing this interface or supply step overrides in {@link BatchChainService.BatchChainRequest}.
 */
public interface BatchStep {

    String stepName();

    StepOutcome execute(BatchChainContext context);

    enum StepStatus {
        SUCCESS,
        SKIPPED,
        FAILED
    }

    record StepOutcome(
            String stepName,
            StepStatus status,
            int recordsProcessed,
            String message
    ) {
        public static StepOutcome success(String stepName, int recordsProcessed, String message) {
            return new StepOutcome(stepName, StepStatus.SUCCESS, recordsProcessed, message);
        }

        public static StepOutcome skipped(String stepName, String message) {
            return new StepOutcome(stepName, StepStatus.SKIPPED, 0, message);
        }

        public static StepOutcome failed(String stepName, String message) {
            return new StepOutcome(stepName, StepStatus.FAILED, 0, message);
        }
    }

    /**
     * Mutable execution context passed sequentially through all steps in a batch chain run.
     */
    class BatchChainContext {
        private final Path workingDirectory;
        private final boolean refreshSeedData;
        private final List<Transaction> backupTransactions = new ArrayList<>();
        private final List<Transaction> systemTransactions = new ArrayList<>();
        private final Map<String, Object> attributes = new ConcurrentHashMap<>();

        public BatchChainContext(Path workingDirectory, boolean refreshSeedData) {
            this.workingDirectory = workingDirectory;
            this.refreshSeedData = refreshSeedData;
        }

        public Path getWorkingDirectory() {
            return workingDirectory;
        }

        public boolean isRefreshSeedData() {
            return refreshSeedData;
        }

        public List<Transaction> getBackupTransactions() {
            return backupTransactions;
        }

        public List<Transaction> getSystemTransactions() {
            return systemTransactions;
        }

        public Map<String, Object> getAttributes() {
            return attributes;
        }
    }
}
