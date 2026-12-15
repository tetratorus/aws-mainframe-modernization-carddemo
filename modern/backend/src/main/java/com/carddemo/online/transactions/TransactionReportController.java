package com.carddemo.online.transactions;

import com.carddemo.online.transactions.TransactionDtos.ReportJobSummaryDto;
import com.carddemo.online.transactions.TransactionDtos.ReportSubmitRequest;
import com.carddemo.online.transactions.TransactionDtos.ReportSubmitResponse;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/reports")
public class TransactionReportController {

    private final TransactionReportService service;

    public TransactionReportController(TransactionReportService service) {
        this.service = service;
    }

    @PostMapping("/transactions")
    public ResponseEntity<ReportSubmitResponse> submitTransactionReport(
            @RequestBody ReportSubmitRequest request
    ) {
        ReportSubmitResponse response = service.submitReport(request);
        HttpStatus status = response.submitted() ? HttpStatus.ACCEPTED : HttpStatus.OK;
        return ResponseEntity.status(status).body(response);
    }

    @GetMapping("/jobs")
    public List<ReportJobSummaryDto> listReportJobs() {
        return service.listJobs();
    }

    @GetMapping("/jobs/{jobId}")
    public ReportJobSummaryDto getReportJob(@PathVariable String jobId) {
        return service.getJob(jobId);
    }
}
