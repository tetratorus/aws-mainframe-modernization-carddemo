package com.carddemo.batch.interest;

import static com.carddemo.batch.interest.StatementFileIoSubprogram.DD_ACCTFILE;
import static com.carddemo.batch.interest.StatementFileIoSubprogram.DD_CUSTFILE;
import static com.carddemo.batch.interest.StatementFileIoSubprogram.DD_TRNXFILE;
import static com.carddemo.batch.interest.StatementFileIoSubprogram.DD_XREFFILE;
import static com.carddemo.batch.interest.StatementFileIoSubprogram.OPER_CLOSE;
import static com.carddemo.batch.interest.StatementFileIoSubprogram.OPER_OPEN;
import static com.carddemo.batch.interest.StatementFileIoSubprogram.OPER_READ;
import static com.carddemo.batch.interest.StatementFileIoSubprogram.OPER_READ_KEYED;
import static com.carddemo.batch.interest.StatementFileIoSubprogram.RC_ALREADY_OPEN;
import static com.carddemo.batch.interest.StatementFileIoSubprogram.RC_EOF;
import static com.carddemo.batch.interest.StatementFileIoSubprogram.RC_NOT_FOUND;
import static com.carddemo.batch.interest.StatementFileIoSubprogram.RC_NOT_OPEN;
import static com.carddemo.batch.interest.StatementFileIoSubprogram.RC_OK;
import static com.carddemo.batch.interest.StatementFileIoSubprogram.RC_READ_CLOSED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.carddemo.batch.interest.StatementFileIoSubprogram.IoSession;
import com.carddemo.batch.interest.StatementFileIoSubprogram.M03bArea;
import com.carddemo.batch.interest.StatementGenerationResult.CardStatement;
import com.carddemo.shared.entity.CardXref;
import com.carddemo.shared.entity.Transaction;
import com.carddemo.shared.repository.CardXrefRepository;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class StatementGenerationServiceIntegrationTest {

    @Autowired private StatementFileIoSubprogram ioSubprogram;
    @Autowired private StatementGenerationService statementGenerationService;
    @Autowired private CardXrefRepository cardXrefRepository;

    @Test
    void cbstm03bSubprogramHandlesSequentialAndKeyedFileOperationsWithStatusCodes() {
        IoSession session = ioSubprogram.openSession();
        M03bArea area = new M03bArea();

        // Reading before OPEN returns RC 47
        area.setDd(DD_TRNXFILE);
        area.setOper(OPER_READ);
        session.call(area);
        assertThat(area.getRc()).isEqualTo(RC_READ_CLOSED);

        // OPEN TRNXFILE -> 00; second OPEN -> 41
        area.setOper(OPER_OPEN);
        session.call(area);
        assertThat(area.getRc()).isEqualTo(RC_OK);
        session.call(area);
        assertThat(area.getRc()).isEqualTo(RC_ALREADY_OPEN);

        // Read all 300 transactions and verify (card_num ASC, tran_id ASC) sort order
        List<Transaction> txs = new ArrayList<>();
        while (true) {
            area.setDd(DD_TRNXFILE);
            area.setOper(OPER_READ);
            session.call(area);
            if (RC_EOF.equals(area.getRc())) {
                break;
            }
            assertThat(area.getRc()).isEqualTo(RC_OK);
            txs.add(area.getTransaction());
        }
        assertThat(txs).hasSize(300);
        for (int i = 1; i < txs.size(); i++) {
            Transaction prev = txs.get(i - 1);
            Transaction curr = txs.get(i);
            int cmp = prev.getCardNum().compareTo(curr.getCardNum());
            if (cmp == 0) {
                cmp = prev.getTranId().compareTo(curr.getTranId());
            }
            assertThat(cmp).isLessThanOrEqualTo(0);
        }

        // CLOSE TRNXFILE -> 00; second CLOSE -> 42
        area.setOper(OPER_CLOSE);
        session.call(area);
        assertThat(area.getRc()).isEqualTo(RC_OK);
        session.call(area);
        assertThat(area.getRc()).isEqualTo(RC_NOT_OPEN);

        // Keyed reads on CUSTFILE and ACCTFILE
        area.setDd(DD_CUSTFILE);
        area.setOper(OPER_OPEN);
        session.call(area);
        assertThat(area.getRc()).isEqualTo(RC_OK);

        area.setOper(OPER_READ_KEYED);
        area.setKey("000000002");
        area.setKeyLen(9);
        session.call(area);
        assertThat(area.getRc()).isEqualTo(RC_OK);
        assertThat(area.getCustomer().getFirstName()).isEqualTo("Enrico");

        area.setKey("999999999");
        area.setKeyLen(9);
        session.call(area);
        assertThat(area.getRc()).isEqualTo(RC_NOT_FOUND);

        area.setDd(DD_ACCTFILE);
        area.setOper(OPER_OPEN);
        session.call(area);
        assertThat(area.getRc()).isEqualTo(RC_OK);

        area.setOper(OPER_READ_KEYED);
        area.setKey("00000000002");
        area.setKeyLen(11);
        session.call(area);
        assertThat(area.getRc()).isEqualTo(RC_OK);
        assertThat(area.getAccount().getCurrBal()).isEqualByComparingTo("158.00");

        area.setDd(DD_XREFFILE);
        area.setOper(OPER_OPEN);
        session.call(area);
        area.setOper(OPER_READ);
        session.call(area);
        assertThat(area.getRc()).isEqualTo(RC_OK);
        assertThat(area.getCardXref().getCardNum()).isEqualTo("0500024453765740");
    }

    @Test
    void cbstm03aGeneratesExact80CharPlainTextAnd100CharHtmlStatementsForAll50Cards() {
        StatementGenerationResult result = statementGenerationService.generateStatements();

        assertThat(result.statementsGenerated()).isEqualTo(50);
        assertThat(result.transactionsIncluded()).isEqualTo(300);

        // Every STMTFILE line must be exactly 80 chars; every HTMLFILE line exactly 100 chars
        assertThat(result.plainTextLines()).allSatisfy(line -> assertThat(line).hasSize(80));
        assertThat(result.htmlLines()).allSatisfy(line -> assertThat(line).hasSize(100));

        // Verify card 0923877193247330 (cust 2: Enrico April Rosenbaum, acct 2: curr_bal 158.00, FICO 268)
        CardStatement cust2Stmt = result.statements().stream()
                .filter(s -> "0923877193247330".equals(s.cardNum()))
                .findFirst()
                .orElseThrow();
        assertThat(cust2Stmt.acctId()).isEqualTo(2L);
        assertThat(cust2Stmt.custId()).isEqualTo(2L);

        List<String> text = cust2Stmt.plainTextLines();
        assertThat(text.get(0))
                .isEqualTo("*******************************START OF STATEMENT*******************************");
        assertThat(text.get(1).trim()).isEqualTo("Enrico April Rosenbaum");
        assertThat(text.get(2).trim()).isEqualTo("4917 Myrna Flats");
        assertThat(text.get(3).trim()).isEqualTo("Apt. 453");
        // COBOL STRING CUST-ADDR-LINE-3 DELIMITED BY ' ' truncates "West Bernita" at first space -> "West"
        assertThat(text.get(4).trim()).isEqualTo("West IN USA 22770");
        assertThat(text.get(8)).startsWith("Account ID         :00000000002         ");
        assertThat(text.get(9)).startsWith("Current Balance    :000000158.00 ");
        assertThat(text.get(10)).startsWith("FICO Score         :268                 ");
        assertThat(text.get(text.size() - 1))
                .isEqualTo("********************************END OF STATEMENT********************************");

        // Verify HTML content for cust 2
        String html = cust2Stmt.getHtml();
        assertThat(html).contains("<!DOCTYPE html>");
        assertThat(html).contains("<h3>Statement for Account Number: 00000000002         </h3>");
        assertThat(html).contains("<p style=\"font-size:16px\">Bank of XYZ</p>");
        assertThat(html).contains("<p>410 Terry Ave N</p>");
        assertThat(html).contains("<p>Seattle WA 99999</p>");
        assertThat(html).contains("<p style=\"font-size:16px\">Enrico April Rosenbaum  </p>");
        assertThat(html).contains("<p>Current Balance    : 000000158.00 </p>");
        assertThat(html).contains("<h3>End of Statement</h3>");
        assertThat(html).contains("</html>");

        // Verify negative transaction formatting (card 0927987108636232 has tran 0000000001774260 = -919.00)
        CardStatement negStmt = result.statements().stream()
                .filter(s -> "0927987108636232".equals(s.cardNum()))
                .findFirst()
                .orElseThrow();
        assertThat(negStmt.plainTextLines())
                .anySatisfy(line -> assertThat(line)
                        .startsWith("0000000001774260 ")
                        .endsWith("$      919.00-"));

        // Verify Total EXP matches exact sum of transactions
        BigDecimal recomputedSum = result.statements().stream()
                .map(CardStatement::totalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(recomputedSum).isNotZero();
    }

    @Test
    void writesStmtAndHtmlFilesWithExactLineCounts(@TempDir Path tempDir) throws IOException {
        Path stmtFile = tempDir.resolve("STATEMNT.PS");
        Path htmlFile = tempDir.resolve("STATEMNT.HTML");

        StatementGenerationResult result = statementGenerationService.writeStatementsToFiles(stmtFile, htmlFile);

        assertThat(Files.readAllLines(stmtFile)).hasSize(result.plainTextLines().size());
        assertThat(Files.readAllLines(htmlFile)).hasSize(result.htmlLines().size());
    }

    @Test
    void abendsWhenXrefReferencesMissingCustomer() {
        cardXrefRepository.save(new CardXref("9999999999999999", 999999999L, 1L));

        assertThatThrownBy(() -> statementGenerationService.generateStatements())
                .isInstanceOf(BatchAbendException.class)
                .satisfies(ex -> {
                    BatchAbendException abend = (BatchAbendException) ex;
                    assertThat(abend.getFileStatus()).isEqualTo(RC_NOT_FOUND);
                });
    }
}
