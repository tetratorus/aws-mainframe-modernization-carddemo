package com.carddemo.batch.posting;

import static org.assertj.core.api.Assertions.assertThat;

import com.carddemo.shared.entity.CardXref;
import com.carddemo.shared.repository.CardXrefRepository;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class DailyTransactionVerificationServiceTest {

    @Autowired
    private DailyTransactionVerificationService verificationService;

    @Autowired
    private CardXrefRepository cardXrefRepository;

    @Test
    void verifiesAllSeedDailyTransactions() {
        Path file = Path.of("../../app/data/ASCII/dailytran.txt").toAbsolutePath().normalize();
        DailyTransactionVerificationService.VerificationResult result = verificationService.verifyFile(file);

        assertThat(result.totalProcessed()).isEqualTo(300);
        assertThat(result.verifiedCount()).isEqualTo(300);
        assertThat(result.invalidCardCount()).isZero();
        assertThat(result.accountNotFoundCount()).isZero();
        assertThat(result.displayLog()).first().isEqualTo("START OF EXECUTION OF PROGRAM CBTRN01C");
        assertThat(result.displayLog()).last().isEqualTo("END OF EXECUTION OF PROGRAM CBTRN01C");
    }

    @Test
    void detectsInvalidCardAndMissingAccount() {
        cardXrefRepository.save(new CardXref("9999888877776666", 999999999L, 99999999999L));

        DailyTransactionRecord unknownCard = new DailyTransactionRecord(
                "TX-BAD-CARD-0001", "01", 1, "POS TERM", "Unknown card",
                new BigDecimal("10.00"), 1L, "M", "C", "12345",
                "1111222233334444", "2022-06-10 10:00:00.000000", "", null);

        DailyTransactionRecord missingAcct = new DailyTransactionRecord(
                "TX-BAD-ACCT-0002", "01", 1, "POS TERM", "Missing acct",
                new BigDecimal("10.00"), 1L, "M", "C", "12345",
                "9999888877776666", "2022-06-10 10:00:00.000000", "", null);

        DailyTransactionVerificationService.VerificationResult result =
                verificationService.verify(List.of(unknownCard, missingAcct));

        assertThat(result.totalProcessed()).isEqualTo(2);
        assertThat(result.verifiedCount()).isZero();
        assertThat(result.invalidCardCount()).isEqualTo(1);
        assertThat(result.accountNotFoundCount()).isEqualTo(1);

        assertThat(result.entries().get(0).status())
                .isEqualTo(DailyTransactionVerificationService.VerificationStatus.INVALID_CARD);
        assertThat(result.entries().get(0).xrefReadStatus()).isEqualTo(4);
        assertThat(result.entries().get(0).message())
                .contains("CARD NUMBER 1111222233334444 COULD NOT BE VERIFIED. SKIPPING TRANSACTION ID-TX-BAD-CARD-0001");

        assertThat(result.entries().get(1).status())
                .isEqualTo(DailyTransactionVerificationService.VerificationStatus.ACCOUNT_NOT_FOUND);
        assertThat(result.entries().get(1).acctReadStatus()).isEqualTo(4);
        assertThat(result.entries().get(1).message())
                .isEqualTo("ACCOUNT 99999999999 NOT FOUND");
    }
}
