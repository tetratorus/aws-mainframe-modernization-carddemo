package com.carddemo.batch.posting;

import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Orchestrates the daily transaction posting batch pipeline matching
 * {@code scripts/run_posting.sh}, {@code POSTTRAN.jcl}, and {@code TRANREPT.jcl}:
 * <ol>
 *   <li>{@code CBTRN01C} — {@link DailyTransactionVerificationService}</li>
 *   <li>{@code CBTRN02C} — {@link TransactionPostingService}</li>
 *   <li>{@code CBTRN03C} — {@link TransactionReportService}</li>
 * </ol>
 */
@Service
public class PostingJobRunner {

    public record PostingPipelineResult(
            DailyTransactionVerificationService.VerificationResult verification,
            TransactionPostingService.PostingResult posting,
            TransactionReportService.TransactionReportResult report
    ) {
    }

    private final DailyTransactionVerificationService verificationService;
    private final TransactionPostingService postingService;
    private final TransactionReportService reportService;

    public PostingJobRunner(
            DailyTransactionVerificationService verificationService,
            TransactionPostingService postingService,
            TransactionReportService reportService) {
        this.verificationService = verificationService;
        this.postingService = postingService;
        this.reportService = reportService;
    }

    public PostingPipelineResult runPipeline(
            List<DailyTransactionRecord> records,
            String reportStartDate,
            String reportEndDate,
            Path rejectOutputFile,
            Path reportOutputFile,
            Clock clock) {
        DailyTransactionVerificationService.VerificationResult verification =
                verificationService.verify(records);
        TransactionPostingService.PostingResult posting =
                postingService.postTransactions(records, rejectOutputFile, clock);
        TransactionReportService.TransactionReportResult report =
                reportService.generateReport(reportStartDate, reportEndDate, reportOutputFile);
        return new PostingPipelineResult(verification, posting, report);
    }

    public PostingPipelineResult runPipelineFromFile(
            Path dalytranFile,
            String reportStartDate,
            String reportEndDate,
            Path rejectOutputFile,
            Path reportOutputFile,
            Clock clock) {
        DailyTransactionVerificationService.VerificationResult verification =
                verificationService.verifyFile(dalytranFile);
        TransactionPostingService.PostingResult posting =
                postingService.postFile(dalytranFile, rejectOutputFile, clock);
        TransactionReportService.TransactionReportResult report =
                reportService.generateReport(reportStartDate, reportEndDate, reportOutputFile);
        return new PostingPipelineResult(verification, posting, report);
    }
}
