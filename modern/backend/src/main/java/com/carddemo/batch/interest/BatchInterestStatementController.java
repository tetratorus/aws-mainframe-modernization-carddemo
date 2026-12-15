package com.carddemo.batch.interest;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoints to invoke the migrated CBACT04C interest calculation and
 * CBSTM03A/CBSTM03B statement generation batch jobs.
 */
@RestController
@RequestMapping("/api/batch")
public class BatchInterestStatementController {

    private static final DateTimeFormatter COMPACT_DATE = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final InterestCalculationService interestCalculationService;
    private final StatementGenerationService statementGenerationService;

    public BatchInterestStatementController(
            InterestCalculationService interestCalculationService,
            StatementGenerationService statementGenerationService) {
        this.interestCalculationService = interestCalculationService;
        this.statementGenerationService = statementGenerationService;
    }

    @PostMapping("/interest/run")
    public ResponseEntity<InterestCalculationResult> runInterestCalculation(
            @RequestParam(name = "parmDate", required = false) String parmDate,
            @RequestParam(name = "persistTransactions", defaultValue = "true") boolean persistTransactions) {
        String effectiveParmDate = (parmDate == null || parmDate.isBlank())
                ? LocalDate.now().format(COMPACT_DATE) + "00"
                : parmDate;
        return ResponseEntity.ok(
                interestCalculationService.calculateInterest(effectiveParmDate, persistTransactions)
        );
    }

    @GetMapping("/statements")
    public ResponseEntity<StatementGenerationResult> generateStatements() {
        return ResponseEntity.ok(statementGenerationService.generateStatements());
    }

    @GetMapping(value = "/statements/text", produces = MediaType.TEXT_PLAIN_VALUE)
    public ResponseEntity<String> generateStatementsPlainText() {
        return ResponseEntity.ok(statementGenerationService.generateStatements().getPlainText());
    }

    @GetMapping(value = "/statements/html", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> generateStatementsHtml() {
        return ResponseEntity.ok(statementGenerationService.generateStatements().getHtml());
    }
}
