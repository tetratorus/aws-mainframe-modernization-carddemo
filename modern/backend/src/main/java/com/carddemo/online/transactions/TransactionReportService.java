package com.carddemo.online.transactions;

import com.carddemo.online.transactions.TransactionDtos.ReportJobSummaryDto;
import com.carddemo.online.transactions.TransactionDtos.ReportSubmitRequest;
import com.carddemo.online.transactions.TransactionDtos.ReportSubmitResponse;
import com.carddemo.online.transactions.TransactionDtos.TransactionListItemDto;
import com.carddemo.shared.entity.Transaction;
import com.carddemo.shared.util.DateUtil;
import jakarta.annotation.PreDestroy;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Port of COBOL CICS program {@code CORPT00C} (CR00): Transaction Reports.
 * Replaces CICS Extra Partition TDQ ({@code JOBS} / {@code INTRDR}) JCL submission
 * with an asynchronous report job trigger backed by the migrated {@code CBTRN03C}
 * batch report service ({@link com.carddemo.batch.posting.TransactionReportService}).
 */
@Service("onlineTransactionReportService")
public class TransactionReportService {

    private static final Pattern DIGITS_ONLY = Pattern.compile("^\\d+$");

    private final OnlineTransactionRepository transactionRepository;
    private final com.carddemo.batch.posting.TransactionReportService batchTransactionReportService;
    private final ConcurrentHashMap<String, ReportJobRecord> jobs = new ConcurrentHashMap<>();
    private final ExecutorService executor = Executors.newFixedThreadPool(2);

    public TransactionReportService(
            OnlineTransactionRepository transactionRepository,
            @Qualifier("batchTransactionReportService")
            com.carddemo.batch.posting.TransactionReportService batchTransactionReportService) {
        this.transactionRepository = transactionRepository;
        this.batchTransactionReportService = batchTransactionReportService;
    }

    @PreDestroy
    public void shutdown() {
        executor.shutdownNow();
    }

    public ReportSubmitResponse submitReport(ReportSubmitRequest req) {
        String reportTypeRaw = req.reportType() == null ? "" : req.reportType().trim().toUpperCase();
        if (reportTypeRaw.isEmpty()) {
            throw new OnlineTransactionsException(
                    HttpStatus.BAD_REQUEST,
                    "Select a report type to print report...",
                    "reportType"
            );
        }

        String reportName;
        String startDate;
        String endDate;

        switch (reportTypeRaw) {
            case "MONTHLY" -> {
                reportName = "Monthly";
                YearMonth ym = YearMonth.now();
                startDate = ym.atDay(1).toString();
                endDate = ym.atEndOfMonth().toString();
            }
            case "YEARLY" -> {
                reportName = "Yearly";
                int year = LocalDate.now().getYear();
                startDate = String.format("%04d-01-01", year);
                endDate = String.format("%04d-12-31", year);
            }
            case "CUSTOM" -> {
                reportName = "Custom";
                DateRange range = validateCustomDateRange(req);
                startDate = range.startDate();
                endDate = range.endDate();
            }
            default -> throw new OnlineTransactionsException(
                    HttpStatus.BAD_REQUEST,
                    "Select a report type to print report...",
                    "reportType"
            );
        }

        // Confirmation evaluation (CORPT00C SUBMIT-JOB-TO-INTRDR lines 464-494)
        String confirm = req.confirm() == null ? "" : req.confirm().trim();
        if (confirm.isEmpty()) {
            return new ReportSubmitResponse(
                    false,
                    true,
                    false,
                    null,
                    reportTypeRaw,
                    reportName,
                    startDate,
                    endDate,
                    "PENDING_CONFIRMATION",
                    "Please confirm to print the " + reportName + " report..."
            );
        }
        if ("N".equalsIgnoreCase(confirm)) {
            return new ReportSubmitResponse(
                    false,
                    false,
                    true,
                    null,
                    reportTypeRaw,
                    reportName,
                    startDate,
                    endDate,
                    "CANCELLED",
                    ""
            );
        }
        if (!"Y".equalsIgnoreCase(confirm)) {
            throw new OnlineTransactionsException(
                    HttpStatus.BAD_REQUEST,
                    "\"" + confirm + "\" is not a valid value to confirm...",
                    "confirm"
            );
        }

        String jobId = "TRNRPT-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        String submittedAt = Instant.now().toString();
        ReportJobRecord job = new ReportJobRecord(
                jobId, reportTypeRaw, reportName, startDate, endDate, submittedAt
        );
        jobs.put(jobId, job);

        CompletableFuture.runAsync(() -> executeReportJob(job), executor);

        String message = reportName + " report submitted for printing ...";
        return new ReportSubmitResponse(
                true,
                false,
                false,
                jobId,
                reportTypeRaw,
                reportName,
                startDate,
                endDate,
                job.status,
                message
        );
    }

    public List<ReportJobSummaryDto> listJobs() {
        return jobs.values().stream()
                .sorted(Comparator.comparing((ReportJobRecord j) -> j.submittedAt).reversed())
                .map(ReportJobRecord::toSummaryDto)
                .toList();
    }

    public ReportJobSummaryDto getJob(String jobId) {
        ReportJobRecord job = jobs.get(jobId);
        if (job == null) {
            throw new OnlineTransactionsException(
                    HttpStatus.NOT_FOUND,
                    "Report job not found: " + jobId,
                    "jobId"
            );
        }
        return job.toSummaryDto();
    }

    private void executeReportJob(ReportJobRecord job) {
        job.status = "RUNNING";
        try {
            List<Transaction> matching = transactionRepository.findByProcDateRange(job.startDate, job.endDate);
            com.carddemo.batch.posting.TransactionReportService.TransactionReportResult batchResult =
                    batchTransactionReportService.generateReportForTransactions(
                            job.startDate, job.endDate, matching, null);
            List<TransactionListItemDto> items = matching.stream()
                    .map(TransactionOnlineService::toListItemDto)
                    .toList();

            job.transactions = items;
            job.reportLines = batchResult.lines();
            job.transactionCount = batchResult.transactionsReported();
            job.totalAmount = batchResult.grandTotal();
            job.status = "COMPLETED";
            job.completedAt = Instant.now().toString();
        } catch (Exception ex) {
            job.status = "FAILED";
            job.errorMessage = ex.getMessage();
            job.completedAt = Instant.now().toString();
        }
    }

    private DateRange validateCustomDateRange(ReportSubmitRequest req) {
        String sMm = requireDatePart(req.startMonth(), "Start Date - Month can NOT be empty...", "startMonth");
        String sDd = requireDatePart(req.startDay(), "Start Date - Day can NOT be empty...", "startDay");
        String sYyyy = requireDatePart(req.startYear(), "Start Date - Year can NOT be empty...", "startYear");
        String eMm = requireDatePart(req.endMonth(), "End Date - Month can NOT be empty...", "endMonth");
        String eDd = requireDatePart(req.endDay(), "End Date - Day can NOT be empty...", "endDay");
        String eYyyy = requireDatePart(req.endYear(), "End Date - Year can NOT be empty...", "endYear");

        int startMonthNum = parseAndValidateMonth(sMm, "Start Date - Not a valid Month...", "startMonth");
        int startDayNum = parseAndValidateDay(sDd, "Start Date - Not a valid Day...", "startDay");
        int startYearNum = parseAndValidateYear(sYyyy, "Start Date - Not a valid Year...", "startYear");

        int endMonthNum = parseAndValidateMonth(eMm, "End Date - Not a valid Month...", "endMonth");
        int endDayNum = parseAndValidateDay(eDd, "End Date - Not a valid Day...", "endDay");
        int endYearNum = parseAndValidateYear(eYyyy, "End Date - Not a valid Year...", "endYear");

        String startDate = String.format("%04d-%02d-%02d", startYearNum, startMonthNum, startDayNum);
        String endDate = String.format("%04d-%02d-%02d", endYearNum, endMonthNum, endDayNum);

        DateUtil.DateValidationResult startValidation = DateUtil.validateDate(startDate, "YYYY-MM-DD");
        if (startValidation.severity() != 0 && startValidation.msgNo() != 2513) {
            throw new OnlineTransactionsException(
                    HttpStatus.BAD_REQUEST,
                    "Start Date - Not a valid date...",
                    "startMonth"
            );
        }

        DateUtil.DateValidationResult endValidation = DateUtil.validateDate(endDate, "YYYY-MM-DD");
        if (endValidation.severity() != 0 && endValidation.msgNo() != 2513) {
            throw new OnlineTransactionsException(
                    HttpStatus.BAD_REQUEST,
                    "End Date - Not a valid date...",
                    "endMonth"
            );
        }

        return new DateRange(startDate, endDate);
    }

    private static String requireDatePart(String val, String msg, String field) {
        if (val == null || val.isBlank()) {
            throw new OnlineTransactionsException(HttpStatus.BAD_REQUEST, msg, field);
        }
        return val.trim();
    }

    private static int parseAndValidateMonth(String raw, String msg, String field) {
        if (!DIGITS_ONLY.matcher(raw).matches() || raw.length() > 2) {
            throw new OnlineTransactionsException(HttpStatus.BAD_REQUEST, msg, field);
        }
        int val = Integer.parseInt(raw);
        if (val < 1 || val > 12) {
            throw new OnlineTransactionsException(HttpStatus.BAD_REQUEST, msg, field);
        }
        return val;
    }

    private static int parseAndValidateDay(String raw, String msg, String field) {
        if (!DIGITS_ONLY.matcher(raw).matches() || raw.length() > 2) {
            throw new OnlineTransactionsException(HttpStatus.BAD_REQUEST, msg, field);
        }
        int val = Integer.parseInt(raw);
        if (val < 1 || val > 31) {
            throw new OnlineTransactionsException(HttpStatus.BAD_REQUEST, msg, field);
        }
        return val;
    }

    private static int parseAndValidateYear(String raw, String msg, String field) {
        if (!DIGITS_ONLY.matcher(raw).matches() || raw.length() > 4) {
            throw new OnlineTransactionsException(HttpStatus.BAD_REQUEST, msg, field);
        }
        return Integer.parseInt(raw);
    }

    private record DateRange(String startDate, String endDate) {
    }

    private static final class ReportJobRecord {
        final String jobId;
        final String reportType;
        final String reportName;
        final String startDate;
        final String endDate;
        final String submittedAt;
        volatile String status = "SUBMITTED";
        volatile String completedAt;
        volatile int transactionCount;
        volatile BigDecimal totalAmount = BigDecimal.ZERO;
        volatile String errorMessage;
        volatile List<TransactionListItemDto> transactions = List.of();
        volatile List<String> reportLines = List.of();

        ReportJobRecord(
                String jobId,
                String reportType,
                String reportName,
                String startDate,
                String endDate,
                String submittedAt
        ) {
            this.jobId = jobId;
            this.reportType = reportType;
            this.reportName = reportName;
            this.startDate = startDate;
            this.endDate = endDate;
            this.submittedAt = submittedAt;
        }

        ReportJobSummaryDto toSummaryDto() {
            return new ReportJobSummaryDto(
                    jobId,
                    reportType,
                    reportName,
                    startDate,
                    endDate,
                    status,
                    submittedAt,
                    completedAt,
                    transactionCount,
                    totalAmount,
                    errorMessage,
                    transactions,
                    reportLines
            );
        }
    }
}
