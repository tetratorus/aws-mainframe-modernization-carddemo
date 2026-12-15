package com.carddemo.batch.posting;

import com.carddemo.shared.entity.CardXref;
import com.carddemo.shared.entity.Transaction;
import com.carddemo.shared.entity.TransactionCategory;
import com.carddemo.shared.entity.TransactionCategoryId;
import com.carddemo.shared.entity.TransactionType;
import com.carddemo.shared.repository.CardXrefRepository;
import com.carddemo.shared.repository.TransactionCategoryRepository;
import com.carddemo.shared.repository.TransactionRepository;
import com.carddemo.shared.repository.TransactionTypeRepository;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Port of {@code CBTRN03C.cbl}, {@code CVTRA07Y.cpy}, and {@code TRANREPT.jcl}:
 * filters posted transactions by {@code TRAN-PROC-TS (1:10)} date range, sorts ascending
 * by {@code TRAN-CARD-NUM} (matching JCL {@code STEP05R SORT}), resolves {@code CARDXREF},
 * {@code TRANTYPE}, and {@code TRANCATG} descriptions, and produces the 133-column
 * {@code TRANREPT} detail and summary report.
 */
@Service("batchTransactionReportService")
public class TransactionReportService {

    private static final Logger log = LoggerFactory.getLogger(TransactionReportService.class);

    public static final int REPORT_WIDTH = 133;
    public static final int DEFAULT_PAGE_SIZE = 20;

    private static final String BLANK_LINE = " ".repeat(REPORT_WIDTH);
    private static final String DASH_LINE = "-".repeat(REPORT_WIDTH);

    public record DateRangeParm(String startDate, String endDate) {
        public static DateRangeParm parseLine(String line) {
            if (line == null || line.length() < 21) {
                throw new PostingBatchException("INVALID DATEPARM RECORD: " + line, "12");
            }
            return new DateRangeParm(line.substring(0, 10), line.substring(11, 21));
        }
    }

    public record TransactionReportResult(
            String startDate,
            String endDate,
            int transactionsReported,
            int totalLines,
            BigDecimal grandTotal,
            List<BigDecimal> pageTotals,
            Map<Long, BigDecimal> accountTotals,
            List<String> lines
    ) {
    }

    private final TransactionRepository transactionRepository;
    private final CardXrefRepository cardXrefRepository;
    private final TransactionTypeRepository transactionTypeRepository;
    private final TransactionCategoryRepository transactionCategoryRepository;

    public TransactionReportService(
            TransactionRepository transactionRepository,
            CardXrefRepository cardXrefRepository,
            TransactionTypeRepository transactionTypeRepository,
            TransactionCategoryRepository transactionCategoryRepository) {
        this.transactionRepository = transactionRepository;
        this.cardXrefRepository = cardXrefRepository;
        this.transactionTypeRepository = transactionTypeRepository;
        this.transactionCategoryRepository = transactionCategoryRepository;
    }

    @Transactional(readOnly = true)
    public TransactionReportResult generateReportFromDateParmFile(Path dateParmFile, Path reportOutputFile) {
        DateRangeParm parm;
        try {
            List<String> lines = Files.readAllLines(dateParmFile, StandardCharsets.ISO_8859_1);
            if (lines.isEmpty()) {
                return new TransactionReportResult(
                        "", "", 0, 0, CobolFormatUtil.scale2(BigDecimal.ZERO), List.of(), Map.of(), List.of());
            }
            parm = DateRangeParm.parseLine(lines.get(0));
        } catch (IOException e) {
            throw new PostingBatchException("ERROR READING DATEPARM FILE: " + dateParmFile, e);
        }
        return generateReport(parm.startDate(), parm.endDate(), reportOutputFile);
    }

    @Transactional(readOnly = true)
    public TransactionReportResult generateReport(String startDate, String endDate) {
        return generateReport(startDate, endDate, null);
    }

    @Transactional(readOnly = true)
    public TransactionReportResult generateReport(String startDate, String endDate, Path reportOutputFile) {
        log.info("START OF EXECUTION OF PROGRAM CBTRN03C");
        log.info("Reporting from {} to {}", startDate, endDate);

        // Matches TRANREPT.jcl STEP05R: filter by TRAN-PROC-DT in [startDate, endDate] and SORT by TRAN-CARD-NUM ASC
        List<Transaction> matched = transactionRepository.findAll().stream()
                .filter(t -> isWithinDateRange(t.getProcTs(), startDate, endDate))
                .sorted(Comparator.comparing(Transaction::getCardNum).thenComparing(Transaction::getTranId))
                .toList();

        return generateReportForTransactions(startDate, endDate, matched, reportOutputFile);
    }

    @Transactional(readOnly = true)
    public TransactionReportResult generateReportForTransactions(
            String startDate, String endDate, List<Transaction> transactions, Path reportOutputFile) {
        List<Transaction> matched = transactions.stream()
                .sorted(Comparator.comparing(Transaction::getCardNum).thenComparing(Transaction::getTranId))
                .toList();

        List<String> reportLines = new ArrayList<>();
        List<BigDecimal> pageTotals = new ArrayList<>();
        Map<Long, BigDecimal> accountTotals = new LinkedHashMap<>();

        boolean firstTime = true;
        int lineCounter = 0;
        BigDecimal pageTotal = CobolFormatUtil.scale2(BigDecimal.ZERO);
        BigDecimal accountTotal = CobolFormatUtil.scale2(BigDecimal.ZERO);
        BigDecimal grandTotal = CobolFormatUtil.scale2(BigDecimal.ZERO);
        String currCardNum = "";
        Long currAcctId = null;

        for (Transaction tran : matched) {
            if (!currCardNum.equals(tran.getCardNum())) {
                if (!firstTime) {
                    lineCounter = writeAccountTotals(reportLines, accountTotal, lineCounter);
                    accountTotals.merge(currAcctId, accountTotal, (a, b) -> CobolFormatUtil.scale2(a.add(b)));
                    accountTotal = CobolFormatUtil.scale2(BigDecimal.ZERO);
                }
                currCardNum = tran.getCardNum();
                String lookupCardNum = currCardNum;
                CardXref xref = cardXrefRepository.findById(lookupCardNum)
                        .orElseThrow(() -> new PostingBatchException("INVALID CARD NUMBER : " + lookupCardNum, "23"));
                currAcctId = xref.getAcctId();
            }

            TransactionType tranType = transactionTypeRepository.findById(tran.getTranTypeCd())
                    .orElseThrow(() -> new PostingBatchException(
                            "INVALID TRANSACTION TYPE : " + tran.getTranTypeCd(), "23"));

            TransactionCategoryId catKey = new TransactionCategoryId(tran.getTranTypeCd(), tran.getTranCatCd());
            TransactionCategory tranCat = transactionCategoryRepository.findById(catKey)
                    .orElseThrow(() -> new PostingBatchException(
                            "INVALID TRAN CATG KEY : " + tran.getTranTypeCd()
                                    + CobolFormatUtil.padLeftZero(tran.getTranCatCd(), 4),
                            "23"));

            if (firstTime) {
                firstTime = false;
                lineCounter = writeHeaders(reportLines, startDate, endDate, lineCounter);
            }

            if (lineCounter % DEFAULT_PAGE_SIZE == 0) {
                grandTotal = CobolFormatUtil.scale2(grandTotal.add(pageTotal));
                pageTotals.add(pageTotal);
                lineCounter = writePageTotals(reportLines, pageTotal, lineCounter);
                pageTotal = CobolFormatUtil.scale2(BigDecimal.ZERO);
                lineCounter = writeHeaders(reportLines, startDate, endDate, lineCounter);
            }

            BigDecimal amt = CobolFormatUtil.scale2(tran.getTranAmt());
            pageTotal = CobolFormatUtil.scale2(pageTotal.add(amt));
            accountTotal = CobolFormatUtil.scale2(accountTotal.add(amt));

            reportLines.add(formatDetailLine(
                    tran.getTranId(),
                    currAcctId,
                    tran.getTranTypeCd(),
                    tranType.getTranTypeDesc(),
                    tran.getTranCatCd(),
                    tranCat.getTranCatTypeDesc(),
                    tran.getTranSource(),
                    amt
            ));
            lineCounter++;
        }

        if (!firstTime) {
            lineCounter = writeAccountTotals(reportLines, accountTotal, lineCounter);
            accountTotals.merge(currAcctId, accountTotal, (a, b) -> CobolFormatUtil.scale2(a.add(b)));

            grandTotal = CobolFormatUtil.scale2(grandTotal.add(pageTotal));
            pageTotals.add(pageTotal);
            lineCounter = writePageTotals(reportLines, pageTotal, lineCounter);

            reportLines.add(formatGrandTotalLine(grandTotal));
        }

        if (reportOutputFile != null) {
            writeReportFile(reportOutputFile, reportLines);
        }

        log.info("END OF EXECUTION OF PROGRAM CBTRN03C (reported={}, grandTotal={})", matched.size(), grandTotal);

        return new TransactionReportResult(
                startDate,
                endDate,
                matched.size(),
                reportLines.size(),
                grandTotal,
                pageTotals,
                accountTotals,
                reportLines
        );
    }

    private static boolean isWithinDateRange(String procTs, String startDate, String endDate) {
        if (procTs == null || procTs.length() < 10) {
            return false;
        }
        String procDate = procTs.substring(0, 10);
        return procDate.compareTo(startDate) >= 0 && procDate.compareTo(endDate) <= 0;
    }

    private static int writeHeaders(List<String> lines, String startDate, String endDate, int lineCounter) {
        lines.add(formatReportNameHeader(startDate, endDate));
        lines.add(BLANK_LINE);
        lines.add(formatTransactionHeader1());
        lines.add(DASH_LINE);
        return lineCounter + 4;
    }

    private static int writePageTotals(List<String> lines, BigDecimal pageTotal, int lineCounter) {
        lines.add(formatPageTotalLine(pageTotal));
        lines.add(DASH_LINE);
        return lineCounter + 2;
    }

    private static int writeAccountTotals(List<String> lines, BigDecimal accountTotal, int lineCounter) {
        lines.add(formatAccountTotalLine(accountTotal));
        lines.add(DASH_LINE);
        return lineCounter + 2;
    }

    public static String formatReportNameHeader(String startDate, String endDate) {
        String raw = CobolFormatUtil.padRight("DALYREPT", 38)
                + CobolFormatUtil.padRight("Daily Transaction Report", 41)
                + "Date Range: "
                + CobolFormatUtil.padRight(startDate, 10)
                + " to "
                + CobolFormatUtil.padRight(endDate, 10);
        return CobolFormatUtil.padRight(raw, REPORT_WIDTH);
    }

    public static String formatTransactionHeader1() {
        String raw = CobolFormatUtil.padRight("Transaction ID", 17)
                + CobolFormatUtil.padRight("Account ID", 12)
                + CobolFormatUtil.padRight("Transaction Type", 19)
                + CobolFormatUtil.padRight("Tran Category", 35)
                + CobolFormatUtil.padRight("Tran Source", 14)
                + " "
                + CobolFormatUtil.padRight("        Amount", 16);
        return CobolFormatUtil.padRight(raw, REPORT_WIDTH);
    }

    public static String formatDetailLine(
            String tranId,
            long acctId,
            String typeCd,
            String typeDesc,
            int catCd,
            String catDesc,
            String source,
            BigDecimal amount) {
        String raw = CobolFormatUtil.padRight(tranId, 16)
                + " "
                + CobolFormatUtil.padLeftZero(acctId, 11)
                + " "
                + CobolFormatUtil.padRight(typeCd, 2)
                + "-"
                + CobolFormatUtil.padRight(typeDesc, 15)
                + " "
                + CobolFormatUtil.padLeftZero(catCd, 4)
                + "-"
                + CobolFormatUtil.padRight(catDesc, 29)
                + " "
                + CobolFormatUtil.padRight(source, 10)
                + "    "
                + CobolFormatUtil.formatCobolAmount(amount, false)
                + "  ";
        return CobolFormatUtil.padRight(raw, REPORT_WIDTH);
    }

    public static String formatPageTotalLine(BigDecimal pageTotal) {
        String raw = CobolFormatUtil.padRight("Page Total", 11)
                + ".".repeat(86)
                + CobolFormatUtil.formatCobolAmount(pageTotal, true);
        return CobolFormatUtil.padRight(raw, REPORT_WIDTH);
    }

    public static String formatAccountTotalLine(BigDecimal accountTotal) {
        String raw = CobolFormatUtil.padRight("Account Total", 13)
                + ".".repeat(84)
                + CobolFormatUtil.formatCobolAmount(accountTotal, true);
        return CobolFormatUtil.padRight(raw, REPORT_WIDTH);
    }

    public static String formatGrandTotalLine(BigDecimal grandTotal) {
        String raw = CobolFormatUtil.padRight("Grand Total", 11)
                + ".".repeat(86)
                + CobolFormatUtil.formatCobolAmount(grandTotal, true);
        return CobolFormatUtil.padRight(raw, REPORT_WIDTH);
    }

    private void writeReportFile(Path reportOutputFile, List<String> lines) {
        try {
            if (reportOutputFile.getParent() != null) {
                Files.createDirectories(reportOutputFile.getParent());
            }
            Files.write(reportOutputFile, lines, StandardCharsets.ISO_8859_1);
        } catch (IOException e) {
            throw new PostingBatchException("ERROR WRITING REPTFILE: " + reportOutputFile, e);
        }
    }
}
