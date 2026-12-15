package com.carddemo.batch.posting;

import com.carddemo.shared.entity.Account;
import com.carddemo.shared.entity.CardXref;
import com.carddemo.shared.entity.Transaction;
import com.carddemo.shared.entity.TransactionCategoryBalance;
import com.carddemo.shared.entity.TransactionCategoryBalanceId;
import com.carddemo.shared.repository.AccountRepository;
import com.carddemo.shared.repository.CardXrefRepository;
import com.carddemo.shared.repository.TransactionCategoryBalanceRepository;
import com.carddemo.shared.repository.TransactionRepository;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Port of {@code CBTRN02C.cbl} and {@code POSTTRAN.jcl}: validates daily transactions,
 * updates {@code accounts} and {@code transaction_category_balances}, writes posted
 * records to {@code transactions}, and emits 430-byte {@code DALYREJS} reject records.
 */
@Service
public class TransactionPostingService {

    private static final Logger log = LoggerFactory.getLogger(TransactionPostingService.class);

    public static final int REASON_INVALID_CARD = 100;
    public static final String DESC_INVALID_CARD = "INVALID CARD NUMBER FOUND";

    public static final int REASON_ACCOUNT_NOT_FOUND = 101;
    public static final String DESC_ACCOUNT_NOT_FOUND = "ACCOUNT RECORD NOT FOUND";

    public static final int REASON_OVERLIMIT = 102;
    public static final String DESC_OVERLIMIT = "OVERLIMIT TRANSACTION";

    public static final int REASON_EXPIRED_ACCOUNT = 103;
    public static final String DESC_EXPIRED_ACCOUNT = "TRANSACTION RECEIVED AFTER ACCT EXPIRATION";

    public static final int REASON_ACCOUNT_REWRITE_NOT_FOUND = 109;

    public static final int REJECT_RECORD_LENGTH = 430;

    public record RejectedTransaction(
            DailyTransactionRecord record,
            int reasonCode,
            String reasonDescription,
            String formattedRejectLine
    ) {
    }

    public record PostingResult(
            int transactionsProcessed,
            int transactionsPosted,
            int transactionsRejected,
            int returnCode,
            List<String> postedTransactionIds,
            List<RejectedTransaction> rejectedTransactions
    ) {
    }

    private final CardXrefRepository cardXrefRepository;
    private final AccountRepository accountRepository;
    private final TransactionCategoryBalanceRepository tcatBalRepository;
    private final TransactionRepository transactionRepository;

    public TransactionPostingService(
            CardXrefRepository cardXrefRepository,
            AccountRepository accountRepository,
            TransactionCategoryBalanceRepository tcatBalRepository,
            TransactionRepository transactionRepository) {
        this.cardXrefRepository = cardXrefRepository;
        this.accountRepository = accountRepository;
        this.tcatBalRepository = tcatBalRepository;
        this.transactionRepository = transactionRepository;
    }

    @Transactional
    public PostingResult postFile(Path dalytranFile, Path rejectOutputFile) {
        return postFile(dalytranFile, rejectOutputFile, Clock.systemDefaultZone());
    }

    @Transactional
    public PostingResult postFile(Path dalytranFile, Path rejectOutputFile, Clock clock) {
        List<DailyTransactionRecord> records;
        try {
            records = DailyTransactionFileParser.parseFile(dalytranFile);
        } catch (IOException e) {
            throw new PostingBatchException("ERROR OPENING OR READING DALYTRAN FILE: " + dalytranFile, e);
        }
        return postTransactions(records, rejectOutputFile, clock);
    }

    @Transactional
    public PostingResult postTransactions(List<DailyTransactionRecord> records) {
        return postTransactions(records, null, Clock.systemDefaultZone());
    }

    @Transactional
    public PostingResult postTransactions(List<DailyTransactionRecord> records, Clock clock) {
        return postTransactions(records, null, clock);
    }

    @Transactional
    public PostingResult postTransactions(
            List<DailyTransactionRecord> records,
            Path rejectOutputFile,
            Clock clock) {
        log.info("START OF EXECUTION OF PROGRAM CBTRN02C");
        Clock effectiveClock = clock == null ? Clock.systemDefaultZone() : clock;

        int transactionCount = 0;
        int rejectCount = 0;
        List<String> postedIds = new ArrayList<>();
        List<RejectedTransaction> rejects = new ArrayList<>();

        for (DailyTransactionRecord record : records) {
            transactionCount++;
            ValidationOutcome validation = validateTransaction(record);

            if (validation.reasonCode == 0) {
                postValidTransaction(record, validation.xref, validation.account, effectiveClock);
                postedIds.add(record.tranId());
            } else {
                rejectCount++;
                String rejectLine = formatRejectRecord(record, validation.reasonCode, validation.reasonDesc);
                rejects.add(new RejectedTransaction(record, validation.reasonCode, validation.reasonDesc, rejectLine));
            }
        }

        if (rejectOutputFile != null) {
            writeRejectFile(rejectOutputFile, rejects);
        }

        int returnCode = rejectCount > 0 ? 4 : 0;
        log.info("TRANSACTIONS PROCESSED : {}", transactionCount);
        log.info("TRANSACTIONS REJECTED  : {}", rejectCount);
        log.info("END OF EXECUTION OF PROGRAM CBTRN02C (RETURN-CODE={})", returnCode);

        return new PostingResult(
                transactionCount,
                postedIds.size(),
                rejectCount,
                returnCode,
                postedIds,
                rejects
        );
    }

    /**
     * Mirrors {@code 1500-VALIDATE-TRAN}, {@code 1500-A-LOOKUP-XREF}, and {@code 1500-B-LOOKUP-ACCT}.
     */
    private ValidationOutcome validateTransaction(DailyTransactionRecord record) {
        String cardNum = record.cardNum() == null ? "" : record.cardNum().trim();
        Optional<CardXref> xrefOpt = cardXrefRepository.findById(cardNum);
        if (xrefOpt.isEmpty()) {
            return new ValidationOutcome(REASON_INVALID_CARD, DESC_INVALID_CARD, null, null);
        }

        CardXref xref = xrefOpt.get();
        Optional<Account> acctOpt = accountRepository.findById(xref.getAcctId());
        if (acctOpt.isEmpty()) {
            return new ValidationOutcome(REASON_ACCOUNT_NOT_FOUND, DESC_ACCOUNT_NOT_FOUND, xref, null);
        }

        Account account = acctOpt.get();
        int reasonCode = 0;
        String reasonDesc = "";

        BigDecimal tranAmt = CobolFormatUtil.scale2(record.tranAmt());
        BigDecimal currCycCredit = CobolFormatUtil.scale2(account.getCurrCycCredit());
        BigDecimal currCycDebit = CobolFormatUtil.scale2(account.getCurrCycDebit());
        BigDecimal creditLimit = CobolFormatUtil.scale2(account.getCreditLimit());

        // COMPUTE WS-TEMP-BAL = ACCT-CURR-CYC-CREDIT - ACCT-CURR-CYC-DEBIT + DALYTRAN-AMT
        BigDecimal tempBal = CobolFormatUtil.scale2(currCycCredit.subtract(currCycDebit).add(tranAmt));

        // IF ACCT-CREDIT-LIMIT >= WS-TEMP-BAL -> OK else 102
        if (creditLimit.compareTo(tempBal) < 0) {
            reasonCode = REASON_OVERLIMIT;
            reasonDesc = DESC_OVERLIMIT;
        }

        // IF ACCT-EXPIRAION-DATE >= DALYTRAN-ORIG-TS (1:10) -> OK else 103
        // Note: In CBTRN02C.cbl this runs unconditionally after the overlimit check, so 103 overwrites 102 if both fail.
        String expDate = account.getExpirationDate() == null ? "" : account.getExpirationDate().trim();
        String origDate = record.origDate();
        if (expDate.compareTo(origDate) < 0) {
            reasonCode = REASON_EXPIRED_ACCOUNT;
            reasonDesc = DESC_EXPIRED_ACCOUNT;
        }

        return new ValidationOutcome(reasonCode, reasonDesc, xref, account);
    }

    /**
     * Mirrors {@code 2000-POST-TRANSACTION}, {@code 2700-UPDATE-TCATBAL},
     * {@code 2800-UPDATE-ACCOUNT-REC}, and {@code 2900-WRITE-TRANSACTION-FILE}.
     */
    private void postValidTransaction(
            DailyTransactionRecord record,
            CardXref xref,
            Account account,
            Clock clock) {
        BigDecimal tranAmt = CobolFormatUtil.scale2(record.tranAmt());
        String procTs = CobolFormatUtil.formatDb2Timestamp(LocalDateTime.now(clock));

        // 2700-UPDATE-TCATBAL
        TransactionCategoryBalanceId tcatId = new TransactionCategoryBalanceId(
                xref.getAcctId(),
                record.tranTypeCd(),
                record.tranCatCd()
        );
        Optional<TransactionCategoryBalance> existingTcat = tcatBalRepository.findById(tcatId);
        if (existingTcat.isEmpty()) {
            log.debug("TCATBAL record not found for key : {}-{}-{} .. Creating.",
                    tcatId.getAcctId(), tcatId.getTypeCd(), tcatId.getCatCd());
            tcatBalRepository.save(new TransactionCategoryBalance(tcatId, tranAmt));
        } else {
            TransactionCategoryBalance tcat = existingTcat.get();
            tcat.setBalance(CobolFormatUtil.scale2(tcat.getBalance().add(tranAmt)));
            tcatBalRepository.save(tcat);
        }

        // 2800-UPDATE-ACCOUNT-REC
        account.setCurrBal(CobolFormatUtil.scale2(account.getCurrBal().add(tranAmt)));
        if (tranAmt.compareTo(BigDecimal.ZERO) >= 0) {
            account.setCurrCycCredit(CobolFormatUtil.scale2(account.getCurrCycCredit().add(tranAmt)));
        } else {
            account.setCurrCycDebit(CobolFormatUtil.scale2(account.getCurrCycDebit().add(tranAmt)));
        }
        accountRepository.save(account);

        // 2900-WRITE-TRANSACTION-FILE
        Transaction entity = new Transaction();
        entity.setTranId(record.tranId());
        entity.setTranTypeCd(record.tranTypeCd());
        entity.setTranCatCd(record.tranCatCd());
        entity.setTranSource(record.tranSource());
        entity.setTranDesc(record.tranDesc());
        entity.setTranAmt(tranAmt);
        entity.setMerchantId(record.merchantId());
        entity.setMerchantName(record.merchantName());
        entity.setMerchantCity(record.merchantCity());
        entity.setMerchantZip(record.merchantZip());
        entity.setCardNum(record.cardNum());
        entity.setOrigTs(record.origTs());
        entity.setProcTs(procTs);
        transactionRepository.save(entity);
    }

    /**
     * Formats a 430-character {@code DALYREJS} record ({@code REJECT-TRAN-DATA PIC X(350)} +
     * {@code WS-VALIDATION-FAIL-REASON PIC 9(04)} + {@code WS-VALIDATION-FAIL-REASON-DESC PIC X(76)}).
     */
    public static String formatRejectRecord(DailyTransactionRecord record, int reasonCode, String reasonDesc) {
        return record.toFixedWidth350()
                + CobolFormatUtil.padLeftZero(reasonCode, 4)
                + CobolFormatUtil.padRight(reasonDesc, 76);
    }

    private void writeRejectFile(Path rejectOutputFile, List<RejectedTransaction> rejects) {
        try {
            if (rejectOutputFile.getParent() != null) {
                Files.createDirectories(rejectOutputFile.getParent());
            }
            List<String> lines = rejects.stream()
                    .map(RejectedTransaction::formattedRejectLine)
                    .toList();
            Files.write(rejectOutputFile, lines, StandardCharsets.ISO_8859_1);
        } catch (IOException e) {
            throw new PostingBatchException("ERROR WRITING TO REJECTS FILE: " + rejectOutputFile, e);
        }
    }

    private record ValidationOutcome(int reasonCode, String reasonDesc, CardXref xref, Account account) {
    }
}
