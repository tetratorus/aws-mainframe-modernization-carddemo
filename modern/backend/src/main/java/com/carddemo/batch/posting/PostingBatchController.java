package com.carddemo.batch.posting;

import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * HTTP trigger endpoints for the daily transaction posting batch programs
 * ({@code CBTRN01C}, {@code CBTRN02C}, {@code CBTRN03C}).
 */
@RestController
@RequestMapping("/api/batch/posting")
public class PostingBatchController {

    private final DailyTransactionVerificationService verificationService;
    private final TransactionPostingService postingService;
    private final TransactionReportService reportService;

    public PostingBatchController(
            DailyTransactionVerificationService verificationService,
            TransactionPostingService postingService,
            TransactionReportService reportService) {
        this.verificationService = verificationService;
        this.postingService = postingService;
        this.reportService = reportService;
    }

    @PostMapping("/verify")
    public ResponseEntity<DailyTransactionVerificationService.VerificationResult> verify(
            @RequestBody List<DailyTransactionRecord> records) {
        return ResponseEntity.ok(verificationService.verify(records));
    }

    @PostMapping("/post")
    public ResponseEntity<TransactionPostingService.PostingResult> post(
            @RequestBody List<DailyTransactionRecord> records) {
        return ResponseEntity.ok(postingService.postTransactions(records));
    }

    @PostMapping("/report")
    public ResponseEntity<TransactionReportService.TransactionReportResult> report(
            @RequestParam String startDate,
            @RequestParam String endDate) {
        return ResponseEntity.ok(reportService.generateReport(startDate, endDate));
    }
}
