package com.carddemo.batch.interest;

import static com.carddemo.batch.interest.CobolFormattingUtil.delimitedBy;
import static com.carddemo.batch.interest.CobolFormattingUtil.formatPic9_9V99TrailingSign;
import static com.carddemo.batch.interest.CobolFormattingUtil.formatPicZ9V99TrailingSign;
import static com.carddemo.batch.interest.CobolFormattingUtil.padLeftZero;
import static com.carddemo.batch.interest.CobolFormattingUtil.padRight;
import static com.carddemo.batch.interest.StatementFileIoSubprogram.DD_ACCTFILE;
import static com.carddemo.batch.interest.StatementFileIoSubprogram.DD_CUSTFILE;
import static com.carddemo.batch.interest.StatementFileIoSubprogram.DD_TRNXFILE;
import static com.carddemo.batch.interest.StatementFileIoSubprogram.DD_XREFFILE;
import static com.carddemo.batch.interest.StatementFileIoSubprogram.OPER_CLOSE;
import static com.carddemo.batch.interest.StatementFileIoSubprogram.OPER_OPEN;
import static com.carddemo.batch.interest.StatementFileIoSubprogram.OPER_READ;
import static com.carddemo.batch.interest.StatementFileIoSubprogram.OPER_READ_KEYED;
import static com.carddemo.batch.interest.StatementFileIoSubprogram.RC_EOF;
import static com.carddemo.batch.interest.StatementFileIoSubprogram.RC_OK;

import com.carddemo.batch.interest.StatementFileIoSubprogram.IoSession;
import com.carddemo.batch.interest.StatementFileIoSubprogram.M03bArea;
import com.carddemo.batch.interest.StatementGenerationResult.CardStatement;
import com.carddemo.shared.entity.Account;
import com.carddemo.shared.entity.CardXref;
import com.carddemo.shared.entity.Customer;
import com.carddemo.shared.entity.Transaction;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Port of COBOL batch program {@code CBSTM03A.CBL} (JCL {@code CREASTMT.JCL}).
 *
 * <p>Uses {@link StatementFileIoSubprogram} ({@code CBSTM03B}) to load all transactions
 * into a card-indexed table ({@code WS-TRNX-TABLE}), then iterates {@code XREFFILE}
 * sequentially, fetches matching {@code CUSTFILE} and {@code ACCTFILE} records, and
 * produces both 80-character plain-text ({@code STMTFILE}) and 100-character HTML
 * ({@code HTMLFILE}) customer statements with exact COBOL formatting.
 */
@Service
public class StatementGenerationService {

    private static final int STMT_LINE_LEN = 80;
    private static final int HTML_LINE_LEN = 100;
    private static final BigDecimal ZERO_2 = BigDecimal.ZERO.setScale(2, RoundingMode.DOWN);

    private static final String ST_LINE0 = "*".repeat(31) + "START OF STATEMENT" + "*".repeat(31);
    private static final String ST_LINE5 = "-".repeat(80);
    private static final String ST_LINE6 = " ".repeat(33) + padRight("Basic Details", 14) + " ".repeat(33);
    private static final String ST_LINE11 = " ".repeat(30) + "TRANSACTION SUMMARY " + " ".repeat(30);
    private static final String ST_LINE13 =
            padRight("Tran ID         ", 16)
                    + padRight("Tran Details    ", 51)
                    + "  Tran Amount";
    private static final String ST_LINE15 = "*".repeat(32) + "END OF STATEMENT" + "*".repeat(32);

    private static final String HTML_L01 = "<!DOCTYPE html>";
    private static final String HTML_L02 = "<html lang=\"en\">";
    private static final String HTML_L03 = "<head>";
    private static final String HTML_L04 = "<meta charset=\"utf-8\">";
    private static final String HTML_L05 = "<title>HTML Table Layout</title>";
    private static final String HTML_L06 = "</head>";
    private static final String HTML_L07 = "<body style=\"margin:0px;\">";
    private static final String HTML_L08 =
            "<table  align=\"center\" frame=\"box\" style=\"width:70%; font:12px Segoe UI,sans-serif;\">";
    private static final String HTML_LTRS = "<tr>";
    private static final String HTML_LTRE = "</tr>";
    private static final String HTML_LTDE = "</td>";
    private static final String HTML_L10 =
            "<td colspan=\"3\" style=\"padding:0px 5px;background-color:#1d1d96b3;\">";
    private static final String HTML_L15 =
            "<td colspan=\"3\" style=\"padding:0px 5px;background-color:#FFAF33;\">";
    private static final String HTML_L16 = "<p style=\"font-size:16px\">Bank of XYZ</p>";
    private static final String HTML_L17 = "<p>410 Terry Ave N</p>";
    private static final String HTML_L18 = "<p>Seattle WA 99999</p>";
    private static final String HTML_L22_35 =
            "<td colspan=\"3\" style=\"padding:0px 5px;background-color:#f2f2f2;\">";
    private static final String HTML_L30_42 =
            "<td colspan=\"3\" style=\"padding:0px 5px;background-color:#33FFD1; text-align:center;\">";
    private static final String HTML_L31 = "<p style=\"font-size:16px\">Basic Details</p>";
    private static final String HTML_L43 = "<p style=\"font-size:16px\">Transaction Summary</p>";
    private static final String HTML_L47 =
            "<td style=\"width:25%; padding:0px 5px; background-color:#33FF5E; text-align:left;\">";
    private static final String HTML_L48 = "<p style=\"font-size:16px\">Tran ID</p>";
    private static final String HTML_L50 =
            "<td style=\"width:55%; padding:0px 5px; background-color:#33FF5E; text-align:left;\">";
    private static final String HTML_L51 = "<p style=\"font-size:16px\">Tran Details</p>";
    private static final String HTML_L53 =
            "<td style=\"width:20%; padding:0px 5px; background-color:#33FF5E; text-align:right;\">";
    private static final String HTML_L54 = "<p style=\"font-size:16px\">Amount</p>";
    private static final String HTML_L58 =
            "<td style=\"width:25%; padding:0px 5px; background-color:#f2f2f2; text-align:left;\">";
    private static final String HTML_L61 =
            "<td style=\"width:55%; padding:0px 5px; background-color:#f2f2f2; text-align:left;\">";
    private static final String HTML_L64 =
            "<td style=\"width:20%; padding:0px 5px; background-color:#f2f2f2; text-align:right;\">";
    private static final String HTML_L75 = "<h3>End of Statement</h3>";
    private static final String HTML_L78 = "</table>";
    private static final String HTML_L79 = "</body>";
    private static final String HTML_L80 = "</html>";

    private final StatementFileIoSubprogram ioSubprogram;

    public StatementGenerationService(StatementFileIoSubprogram ioSubprogram) {
        this.ioSubprogram = ioSubprogram;
    }

    /**
     * Executes {@code CBSTM03A} end-to-end across all cards in {@code XREFFILE}.
     */
    @Transactional(readOnly = true)
    public StatementGenerationResult generateStatements() {
        IoSession session = ioSubprogram.openSession();
        M03bArea area = new M03bArea();

        // 8100-TRNXFILE-OPEN + 8500-READTRNX-READ: load transactions grouped by card_num
        openFile(session, area, DD_TRNXFILE);
        Map<String, List<Transaction>> trnxTable = loadTransactionTable(session, area);

        // 8200-XREFFILE-OPEN, 8300-CUSTFILE-OPEN, 8400-ACCTFILE-OPEN
        openFile(session, area, DD_XREFFILE);
        openFile(session, area, DD_CUSTFILE);
        openFile(session, area, DD_ACCTFILE);

        List<String> allPlainText = new ArrayList<>();
        List<String> allHtml = new ArrayList<>();
        List<CardStatement> statements = new ArrayList<>();
        int totalTransactionsIncluded = 0;

        // 1000-MAINLINE
        while (true) {
            CardXref xref = readNextXref(session, area);
            if (xref == null) {
                break;
            }
            Customer customer = readCustomer(session, area, xref.getCustId());
            Account account = readAccount(session, area, xref.getAcctId());
            List<Transaction> cardTransactions = trnxTable.getOrDefault(xref.getCardNum(), List.of());

            CardStatement statement = buildCardStatement(xref, customer, account, cardTransactions);
            statements.add(statement);
            allPlainText.addAll(statement.plainTextLines());
            allHtml.addAll(statement.htmlLines());
            totalTransactionsIncluded += statement.transactionCount();
        }

        // 9100..9400 CLOSE
        closeFile(session, area, DD_TRNXFILE);
        closeFile(session, area, DD_XREFFILE);
        closeFile(session, area, DD_CUSTFILE);
        closeFile(session, area, DD_ACCTFILE);

        return new StatementGenerationResult(
                statements.size(),
                totalTransactionsIncluded,
                List.copyOf(allPlainText),
                List.copyOf(allHtml),
                List.copyOf(statements)
        );
    }

    /**
     * Generates statements and writes {@code STMTFILE} (80-char lines) and {@code HTMLFILE} (100-char lines).
     */
    @Transactional(readOnly = true)
    public StatementGenerationResult writeStatementsToFiles(Path stmtFile, Path htmlFile) throws IOException {
        StatementGenerationResult result = generateStatements();
        Files.write(stmtFile, result.plainTextLines(), StandardCharsets.UTF_8);
        Files.write(htmlFile, result.htmlLines(), StandardCharsets.UTF_8);
        return result;
    }

    private Map<String, List<Transaction>> loadTransactionTable(IoSession session, M03bArea area) {
        Map<String, List<Transaction>> table = new LinkedHashMap<>();
        while (true) {
            area.setDd(DD_TRNXFILE);
            area.setOper(OPER_READ);
            area.setRc(RC_OK);
            session.call(area);

            if (RC_OK.equals(area.getRc()) || "04".equals(area.getRc())) {
                Transaction tx = area.getTransaction();
                table.computeIfAbsent(tx.getCardNum(), k -> new ArrayList<>()).add(tx);
            } else if (RC_EOF.equals(area.getRc())) {
                break;
            } else {
                throw new BatchAbendException(999, area.getRc(), "ERROR READING TRNXFILE, RC=" + area.getRc());
            }
        }
        return table;
    }

    private void openFile(IoSession session, M03bArea area, String dd) {
        area.setDd(dd);
        area.setOper(OPER_OPEN);
        area.setRc(RC_OK);
        session.call(area);
        if (!RC_OK.equals(area.getRc()) && !"04".equals(area.getRc())) {
            throw new BatchAbendException(999, area.getRc(), "ERROR OPENING " + dd + ", RC=" + area.getRc());
        }
    }

    private void closeFile(IoSession session, M03bArea area, String dd) {
        area.setDd(dd);
        area.setOper(OPER_CLOSE);
        area.setRc(RC_OK);
        session.call(area);
        if (!RC_OK.equals(area.getRc()) && !"04".equals(area.getRc())) {
            throw new BatchAbendException(999, area.getRc(), "ERROR CLOSING " + dd + ", RC=" + area.getRc());
        }
    }

    private CardXref readNextXref(IoSession session, M03bArea area) {
        area.setDd(DD_XREFFILE);
        area.setOper(OPER_READ);
        area.setRc(RC_OK);
        session.call(area);
        if (RC_OK.equals(area.getRc())) {
            return area.getCardXref();
        }
        if (RC_EOF.equals(area.getRc())) {
            return null;
        }
        throw new BatchAbendException(999, area.getRc(), "ERROR READING XREFFILE, RC=" + area.getRc());
    }

    private Customer readCustomer(IoSession session, M03bArea area, Long custId) {
        String key = padLeftZero(custId, 9);
        area.setDd(DD_CUSTFILE);
        area.setOper(OPER_READ_KEYED);
        area.setKey(key);
        area.setKeyLen(9);
        area.setRc(RC_OK);
        session.call(area);
        if (!RC_OK.equals(area.getRc())) {
            throw new BatchAbendException(999, area.getRc(), "ERROR READING CUSTFILE, RC=" + area.getRc());
        }
        return area.getCustomer();
    }

    private Account readAccount(IoSession session, M03bArea area, Long acctId) {
        String key = padLeftZero(acctId, 11);
        area.setDd(DD_ACCTFILE);
        area.setOper(OPER_READ_KEYED);
        area.setKey(key);
        area.setKeyLen(11);
        area.setRc(RC_OK);
        session.call(area);
        if (!RC_OK.equals(area.getRc())) {
            throw new BatchAbendException(999, area.getRc(), "ERROR READING ACCTFILE, RC=" + area.getRc());
        }
        return area.getAccount();
    }

    /**
     * Builds exact 80-char plain-text and 100-char HTML lines for a single card statement
     * (paragraphs 5000-CREATE-STATEMENT, 5100-WRITE-HTML-HEADER, 5200-WRITE-HTML-NMADBS,
     * 4000-TRNXFILE-GET, and 6000-WRITE-TRANS).
     */
    private CardStatement buildCardStatement(
            CardXref xref,
            Customer customer,
            Account account,
            List<Transaction> transactions) {
        List<String> text = new ArrayList<>();
        List<String> html = new ArrayList<>();

        // Format fields matching 5000-CREATE-STATEMENT
        String stName = padRight(
                delimitedBy(customer.getFirstName(), " ") + " "
                        + delimitedBy(customer.getMiddleName(), " ") + " "
                        + delimitedBy(customer.getLastName(), " ") + " ",
                75
        );
        String stAdd1 = padRight(customer.getAddrLine1(), 50);
        String stAdd2 = padRight(customer.getAddrLine2(), 50);
        String stAdd3 = padRight(
                delimitedBy(customer.getAddrLine3(), " ") + " "
                        + delimitedBy(customer.getAddrStateCd(), " ") + " "
                        + delimitedBy(customer.getAddrCountryCd(), " ") + " "
                        + delimitedBy(customer.getAddrZip(), " ") + " ",
                80
        );
        String stAcctId = padRight(padLeftZero(account.getAcctId(), 11), 20);
        String stCurrBal = formatPic9_9V99TrailingSign(account.getCurrBal());
        int fico = customer.getFicoCreditScore() == null ? 0 : customer.getFicoCreditScore();
        String stFicoScore = padRight(padLeftZero(fico, 3), 20);

        // Plain-text header (ST-LINE0 .. ST-LINE13 + ST-LINE12)
        text.add(ST_LINE0);
        text.add(padRight(stName + " ".repeat(5), STMT_LINE_LEN));
        text.add(padRight(stAdd1 + " ".repeat(30), STMT_LINE_LEN));
        text.add(padRight(stAdd2 + " ".repeat(30), STMT_LINE_LEN));
        text.add(stAdd3);
        text.add(ST_LINE5);
        text.add(ST_LINE6);
        text.add(ST_LINE5);
        text.add(padRight("Account ID         :" + stAcctId + " ".repeat(40), STMT_LINE_LEN));
        text.add(padRight("Current Balance    :" + stCurrBal + " ".repeat(47), STMT_LINE_LEN));
        text.add(padRight("FICO Score         :" + stFicoScore + " ".repeat(40), STMT_LINE_LEN));
        text.add(ST_LINE5);
        text.add(ST_LINE11);
        text.add(ST_LINE5);
        text.add(ST_LINE13);
        text.add(ST_LINE5);

        // HTML header (5100-WRITE-HTML-HEADER)
        addHtml(html, HTML_L01);
        addHtml(html, HTML_L02);
        addHtml(html, HTML_L03);
        addHtml(html, HTML_L04);
        addHtml(html, HTML_L05);
        addHtml(html, HTML_L06);
        addHtml(html, HTML_L07);
        addHtml(html, HTML_L08);
        addHtml(html, HTML_LTRS);
        addHtml(html, HTML_L10);
        addHtml(html, "<h3>Statement for Account Number: " + stAcctId + "</h3>");
        addHtml(html, HTML_LTDE);
        addHtml(html, HTML_LTRE);
        addHtml(html, HTML_LTRS);
        addHtml(html, HTML_L15);
        addHtml(html, HTML_L16);
        addHtml(html, HTML_L17);
        addHtml(html, HTML_L18);
        addHtml(html, HTML_LTDE);
        addHtml(html, HTML_LTRE);
        addHtml(html, HTML_LTRS);
        addHtml(html, HTML_L22_35);

        // HTML name, address, basic details, and table header (5200-WRITE-HTML-NMADBS)
        String l23Name = stName.substring(0, 50);
        addHtml(html, "<p style=\"font-size:16px\">" + delimitedBy(l23Name, "  ") + "  </p>");
        addHtml(html, "<p>" + delimitedBy(stAdd1, "  ") + "  </p>");
        addHtml(html, "<p>" + delimitedBy(stAdd2, "  ") + "  </p>");
        addHtml(html, "<p>" + delimitedBy(stAdd3, "  ") + "  </p>");
        addHtml(html, HTML_LTDE);
        addHtml(html, HTML_LTRE);
        addHtml(html, HTML_LTRS);
        addHtml(html, HTML_L30_42);
        addHtml(html, HTML_L31);
        addHtml(html, HTML_LTDE);
        addHtml(html, HTML_LTRE);
        addHtml(html, HTML_LTRS);
        addHtml(html, HTML_L22_35);
        addHtml(html, "<p>Account ID         : " + stAcctId + "</p>");
        addHtml(html, "<p>Current Balance    : " + stCurrBal + "</p>");
        addHtml(html, "<p>FICO Score         : " + stFicoScore + "</p>");
        addHtml(html, HTML_LTDE);
        addHtml(html, HTML_LTRE);
        addHtml(html, HTML_LTRS);
        addHtml(html, HTML_L30_42);
        addHtml(html, HTML_L43);
        addHtml(html, HTML_LTDE);
        addHtml(html, HTML_LTRE);
        addHtml(html, HTML_LTRS);
        addHtml(html, HTML_L47);
        addHtml(html, HTML_L48);
        addHtml(html, HTML_LTDE);
        addHtml(html, HTML_L50);
        addHtml(html, HTML_L51);
        addHtml(html, HTML_LTDE);
        addHtml(html, HTML_L53);
        addHtml(html, HTML_L54);
        addHtml(html, HTML_LTDE);
        addHtml(html, HTML_LTRE);

        // Transactions (4000-TRNXFILE-GET + 6000-WRITE-TRANS)
        BigDecimal wsTotalAmt = ZERO_2;
        for (Transaction tx : transactions) {
            String stTranId = padRight(tx.getTranId(), 16);
            String stTranDt = padRight(tx.getTranDesc(), 49);
            String stTranAmt = formatPicZ9V99TrailingSign(tx.getTranAmt());

            text.add(stTranId + " " + stTranDt + "$" + stTranAmt);

            addHtml(html, HTML_LTRS);
            addHtml(html, HTML_L58);
            addHtml(html, "<p>" + stTranId + "</p>");
            addHtml(html, HTML_LTDE);
            addHtml(html, HTML_L61);
            addHtml(html, "<p>" + stTranDt + "</p>");
            addHtml(html, HTML_LTDE);
            addHtml(html, HTML_L64);
            addHtml(html, "<p>" + stTranAmt + "</p>");
            addHtml(html, HTML_LTDE);
            addHtml(html, HTML_LTRE);

            wsTotalAmt = wsTotalAmt.add(tx.getTranAmt());
        }

        // Plain-text footer (ST-LINE12, ST-LINE14A, ST-LINE15)
        text.add(ST_LINE5);
        text.add("Total EXP:" + " ".repeat(56) + "$" + formatPicZ9V99TrailingSign(wsTotalAmt));
        text.add(ST_LINE15);

        // HTML footer
        addHtml(html, HTML_LTRS);
        addHtml(html, HTML_L10);
        addHtml(html, HTML_L75);
        addHtml(html, HTML_LTDE);
        addHtml(html, HTML_LTRE);
        addHtml(html, HTML_L78);
        addHtml(html, HTML_L79);
        addHtml(html, HTML_L80);

        return new CardStatement(
                xref.getCardNum(),
                account.getAcctId(),
                customer.getCustId(),
                transactions.size(),
                wsTotalAmt.setScale(2, RoundingMode.DOWN),
                List.copyOf(text),
                List.copyOf(html)
        );
    }

    private static void addHtml(List<String> html, String line) {
        html.add(padRight(line, HTML_LINE_LEN));
    }
}
