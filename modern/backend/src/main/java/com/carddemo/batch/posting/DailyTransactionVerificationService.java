package com.carddemo.batch.posting;

import com.carddemo.shared.entity.Account;
import com.carddemo.shared.entity.CardXref;
import com.carddemo.shared.repository.AccountRepository;
import com.carddemo.shared.repository.CardXrefRepository;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Port of {@code CBTRN01C.cbl}: daily transaction verification against
 * {@code CARDXREF} ({@link CardXrefRepository}) and {@code ACCTDAT} ({@link AccountRepository}).
 */
@Service
public class DailyTransactionVerificationService {

    private static final Logger log = LoggerFactory.getLogger(DailyTransactionVerificationService.class);

    public enum VerificationStatus {
        VERIFIED,
        INVALID_CARD,
        ACCOUNT_NOT_FOUND
    }

    public record VerificationEntry(
            String tranId,
            String cardNum,
            Long acctId,
            Long custId,
            VerificationStatus status,
            int xrefReadStatus,
            int acctReadStatus,
            String message
    ) {
    }

    public record VerificationResult(
            int totalProcessed,
            int verifiedCount,
            int invalidCardCount,
            int accountNotFoundCount,
            List<VerificationEntry> entries,
            List<String> displayLog
    ) {
    }

    private final CardXrefRepository cardXrefRepository;
    private final AccountRepository accountRepository;

    public DailyTransactionVerificationService(
            CardXrefRepository cardXrefRepository,
            AccountRepository accountRepository) {
        this.cardXrefRepository = cardXrefRepository;
        this.accountRepository = accountRepository;
    }

    @Transactional(readOnly = true)
    public VerificationResult verifyFile(Path dalytranFile) {
        try {
            List<DailyTransactionRecord> records = DailyTransactionFileParser.parseFile(dalytranFile);
            return verify(records);
        } catch (IOException e) {
            throw new PostingBatchException("ERROR OPENING OR READING DAILY TRANSACTION FILE: " + dalytranFile, e);
        }
    }

    @Transactional(readOnly = true)
    public VerificationResult verify(List<DailyTransactionRecord> records) {
        List<String> displayLog = new ArrayList<>();
        List<VerificationEntry> entries = new ArrayList<>(records.size());
        displayLog.add("START OF EXECUTION OF PROGRAM CBTRN01C");
        log.info("START OF EXECUTION OF PROGRAM CBTRN01C");

        int verifiedCount = 0;
        int invalidCardCount = 0;
        int accountNotFoundCount = 0;

        for (DailyTransactionRecord record : records) {
            String cardNum = record.cardNum() == null ? "" : record.cardNum().trim();
            Optional<CardXref> xrefOpt = cardXrefRepository.findById(cardNum);

            if (xrefOpt.isEmpty()) {
                displayLog.add("INVALID CARD NUMBER FOR XREF");
                String msg = "CARD NUMBER " + CobolFormatUtil.padRight(cardNum, 16)
                        + " COULD NOT BE VERIFIED. SKIPPING TRANSACTION ID-" + record.tranId();
                displayLog.add(msg);
                invalidCardCount++;
                entries.add(new VerificationEntry(
                        record.tranId(),
                        cardNum,
                        null,
                        null,
                        VerificationStatus.INVALID_CARD,
                        4,
                        0,
                        msg
                ));
                continue;
            }

            CardXref xref = xrefOpt.get();
            String paddedAcctId = CobolFormatUtil.padLeftZero(xref.getAcctId(), 11);
            String paddedCustId = CobolFormatUtil.padLeftZero(xref.getCustId(), 9);
            displayLog.add("SUCCESSFUL READ OF XREF");
            displayLog.add("CARD NUMBER: " + CobolFormatUtil.padRight(xref.getCardNum(), 16));
            displayLog.add("ACCOUNT ID : " + paddedAcctId);
            displayLog.add("CUSTOMER ID: " + paddedCustId);

            Optional<Account> acctOpt = accountRepository.findById(xref.getAcctId());
            if (acctOpt.isEmpty()) {
                displayLog.add("INVALID ACCOUNT NUMBER FOUND");
                String msg = "ACCOUNT " + paddedAcctId + " NOT FOUND";
                displayLog.add(msg);
                accountNotFoundCount++;
                entries.add(new VerificationEntry(
                        record.tranId(),
                        cardNum,
                        xref.getAcctId(),
                        xref.getCustId(),
                        VerificationStatus.ACCOUNT_NOT_FOUND,
                        0,
                        4,
                        msg
                ));
            } else {
                displayLog.add("SUCCESSFUL READ OF ACCOUNT FILE");
                verifiedCount++;
                entries.add(new VerificationEntry(
                        record.tranId(),
                        cardNum,
                        xref.getAcctId(),
                        xref.getCustId(),
                        VerificationStatus.VERIFIED,
                        0,
                        0,
                        "VERIFIED"
                ));
            }
        }

        displayLog.add("END OF EXECUTION OF PROGRAM CBTRN01C");
        log.info("END OF EXECUTION OF PROGRAM CBTRN01C (processed={}, verified={}, invalidCard={}, acctNotFound={})",
                records.size(), verifiedCount, invalidCardCount, accountNotFoundCount);

        return new VerificationResult(
                records.size(),
                verifiedCount,
                invalidCardCount,
                accountNotFoundCount,
                entries,
                displayLog
        );
    }
}
