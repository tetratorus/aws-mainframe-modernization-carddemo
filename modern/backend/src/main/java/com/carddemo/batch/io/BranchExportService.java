package com.carddemo.batch.io;

import com.carddemo.shared.entity.Account;
import com.carddemo.shared.entity.Card;
import com.carddemo.shared.entity.CardXref;
import com.carddemo.shared.entity.Customer;
import com.carddemo.shared.entity.Transaction;
import com.carddemo.shared.repository.AccountRepository;
import com.carddemo.shared.repository.CardRepository;
import com.carddemo.shared.repository.CardXrefRepository;
import com.carddemo.shared.repository.CustomerRepository;
import com.carddemo.shared.repository.TransactionRepository;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

/**
 * Migrated COBOL batch program {@code CBEXPORT.cbl} (JCL {@code CBEXPORT.jcl}, copybook {@code CVEXPORT.cpy}).
 * Exports normalized CardDemo master tables in exact COBOL sequence:
 * Customers ({@code C}), Accounts ({@code A}), Cross-References ({@code X}),
 * Transactions ({@code T}), and Cards ({@code D}) into 500-byte binary {@code CVEXPORT} records.
 */
@Service
public class BranchExportService {

    public static final int EXPORT_RECLEN = 500;
    public static final String DEFAULT_BRANCH_ID = "0001";
    public static final String DEFAULT_REGION_CODE = "NORTH";

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final CustomerRepository customerRepository;
    private final AccountRepository accountRepository;
    private final CardXrefRepository cardXrefRepository;
    private final TransactionRepository transactionRepository;
    private final CardRepository cardRepository;

    public BranchExportService(
            CustomerRepository customerRepository,
            AccountRepository accountRepository,
            CardXrefRepository cardXrefRepository,
            TransactionRepository transactionRepository,
            CardRepository cardRepository) {
        this.customerRepository = customerRepository;
        this.accountRepository = accountRepository;
        this.cardXrefRepository = cardXrefRepository;
        this.transactionRepository = transactionRepository;
        this.cardRepository = cardRepository;
    }

    public record ExportRecordSummary(
            String recordType,
            long sequenceNum,
            String timestamp,
            String branchId,
            String regionCode,
            byte[] rawBytes
    ) {
    }

    public record ExportResult(
            String exportDate,
            String exportTime,
            String formattedTimestamp,
            int customersExported,
            int accountsExported,
            int xrefsExported,
            int transactionsExported,
            int cardsExported,
            int totalRecordsExported,
            List<ExportRecordSummary> records
    ) {
    }

    public ExportResult execute() {
        return execute(null, LocalDateTime.now(), DEFAULT_BRANCH_ID, DEFAULT_REGION_CODE);
    }

    public ExportResult execute(Path exportFile) {
        return execute(exportFile, LocalDateTime.now(), DEFAULT_BRANCH_ID, DEFAULT_REGION_CODE);
    }

    public ExportResult execute(Path exportFile, LocalDateTime exportDateTime, String branchId, String regionCode) {
        LocalDateTime now = exportDateTime == null ? LocalDateTime.now() : exportDateTime;
        String effectiveBranch = branchId == null ? DEFAULT_BRANCH_ID : branchId;
        String effectiveRegion = regionCode == null ? DEFAULT_REGION_CODE : regionCode;

        String exportDate = now.format(DATE_FMT);
        String exportTime = now.format(TIME_FMT);
        String formattedTimestamp = CobolFormatUtil.formatAlpha(exportDate + " " + exportTime + ".00", 26);

        List<Customer> customers = customerRepository.findAll(Sort.by(Sort.Direction.ASC, "custId"));
        List<Account> accounts = accountRepository.findAll(Sort.by(Sort.Direction.ASC, "acctId"));
        List<CardXref> xrefs = cardXrefRepository.findAll(Sort.by(Sort.Direction.ASC, "cardNum"));
        List<Transaction> transactions = transactionRepository.findAll(Sort.by(Sort.Direction.ASC, "tranId"));
        List<Card> cards = cardRepository.findAll(Sort.by(Sort.Direction.ASC, "cardNum"));

        int total = customers.size() + accounts.size() + xrefs.size() + transactions.size() + cards.size();
        List<ExportRecordSummary> records = new ArrayList<>(total);
        ByteArrayOutputStream out = new ByteArrayOutputStream(total * EXPORT_RECLEN);
        long seq = 0;

        for (Customer c : customers) {
            byte[] raw = encodeCustomerRecord(c, ++seq, formattedTimestamp, effectiveBranch, effectiveRegion);
            records.add(new ExportRecordSummary("C", seq, formattedTimestamp, effectiveBranch, effectiveRegion, raw));
            out.writeBytes(raw);
        }
        for (Account a : accounts) {
            byte[] raw = encodeAccountRecord(a, ++seq, formattedTimestamp, effectiveBranch, effectiveRegion);
            records.add(new ExportRecordSummary("A", seq, formattedTimestamp, effectiveBranch, effectiveRegion, raw));
            out.writeBytes(raw);
        }
        for (CardXref x : xrefs) {
            byte[] raw = encodeXrefRecord(x, ++seq, formattedTimestamp, effectiveBranch, effectiveRegion);
            records.add(new ExportRecordSummary("X", seq, formattedTimestamp, effectiveBranch, effectiveRegion, raw));
            out.writeBytes(raw);
        }
        for (Transaction t : transactions) {
            byte[] raw = encodeTransactionRecord(t, ++seq, formattedTimestamp, effectiveBranch, effectiveRegion);
            records.add(new ExportRecordSummary("T", seq, formattedTimestamp, effectiveBranch, effectiveRegion, raw));
            out.writeBytes(raw);
        }
        for (Card d : cards) {
            byte[] raw = encodeCardRecord(d, ++seq, formattedTimestamp, effectiveBranch, effectiveRegion);
            records.add(new ExportRecordSummary("D", seq, formattedTimestamp, effectiveBranch, effectiveRegion, raw));
            out.writeBytes(raw);
        }

        if (exportFile != null) {
            try {
                if (exportFile.getParent() != null) {
                    Files.createDirectories(exportFile.getParent());
                }
                Files.write(exportFile, out.toByteArray());
            } catch (IOException e) {
                throw new BatchIoException("CBEXPORT: Error writing export file " + exportFile, e);
            }
        }

        return new ExportResult(
                exportDate,
                exportTime,
                formattedTimestamp,
                customers.size(),
                accounts.size(),
                xrefs.size(),
                transactions.size(),
                cards.size(),
                records.size(),
                List.copyOf(records)
        );
    }

    private byte[] initHeader(String recType, long seq, String timestamp, String branchId, String regionCode) {
        byte[] raw = CobolFormatUtil.blankRecord(EXPORT_RECLEN);
        CobolFormatUtil.writeAscii(raw, 0, recType, 1);
        CobolFormatUtil.writeAscii(raw, 1, timestamp, 26);
        CobolFormatUtil.writeBytes(raw, 27, CobolFormatUtil.encodeComp(seq, 4));
        CobolFormatUtil.writeAscii(raw, 31, branchId, 4);
        CobolFormatUtil.writeAscii(raw, 35, regionCode, 5);
        return raw;
    }

    private byte[] encodeCustomerRecord(Customer c, long seq, String ts, String branch, String region) {
        byte[] raw = initHeader("C", seq, ts, branch, region);
        CobolFormatUtil.writeBytes(raw, 40, CobolFormatUtil.encodeComp(c.getCustId() == null ? 0L : c.getCustId(), 4));
        CobolFormatUtil.writeAscii(raw, 44, c.getFirstName(), 25);
        CobolFormatUtil.writeAscii(raw, 69, c.getMiddleName(), 25);
        CobolFormatUtil.writeAscii(raw, 94, c.getLastName(), 25);
        CobolFormatUtil.writeAscii(raw, 119, c.getAddrLine1(), 50);
        CobolFormatUtil.writeAscii(raw, 169, c.getAddrLine2(), 50);
        CobolFormatUtil.writeAscii(raw, 219, c.getAddrLine3(), 50);
        CobolFormatUtil.writeAscii(raw, 269, c.getAddrStateCd(), 2);
        CobolFormatUtil.writeAscii(raw, 271, c.getAddrCountryCd(), 3);
        CobolFormatUtil.writeAscii(raw, 274, c.getAddrZip(), 10);
        CobolFormatUtil.writeAscii(raw, 284, c.getPhoneNum1(), 15);
        CobolFormatUtil.writeAscii(raw, 299, c.getPhoneNum2(), 15);
        CobolFormatUtil.writeAscii(raw, 314, CobolFormatUtil.formatUnsigned(c.getSsn(), 9), 9);
        CobolFormatUtil.writeAscii(raw, 323, c.getGovtIssuedId(), 20);
        CobolFormatUtil.writeAscii(raw, 343, c.getDobYyyyMmDd(), 10);
        CobolFormatUtil.writeAscii(raw, 353, c.getEftAccountId(), 10);
        CobolFormatUtil.writeAscii(raw, 363, c.getPriCardHolderInd(), 1);
        BigDecimal fico = BigDecimal.valueOf(c.getFicoCreditScore() == null ? 0 : c.getFicoCreditScore());
        CobolFormatUtil.writeBytes(raw, 364, CobolFormatUtil.encodeComp3(fico, 3, 0, false));
        return raw;
    }

    private byte[] encodeAccountRecord(Account a, long seq, String ts, String branch, String region) {
        byte[] raw = initHeader("A", seq, ts, branch, region);
        CobolFormatUtil.writeAscii(raw, 40, CobolFormatUtil.formatUnsigned(a.getAcctId(), 11), 11);
        CobolFormatUtil.writeAscii(raw, 51, a.getActiveStatus(), 1);
        CobolFormatUtil.writeBytes(raw, 52, CobolFormatUtil.encodeComp3(a.getCurrBal(), 12, 2, true));
        CobolFormatUtil.writeAscii(raw, 59, CobolFormatUtil.formatZonedSigned(a.getCreditLimit(), 12, 2), 12);
        CobolFormatUtil.writeBytes(raw, 71, CobolFormatUtil.encodeComp3(a.getCashCreditLimit(), 12, 2, true));
        CobolFormatUtil.writeAscii(raw, 78, a.getOpenDate(), 10);
        CobolFormatUtil.writeAscii(raw, 88, a.getExpirationDate(), 10);
        CobolFormatUtil.writeAscii(raw, 98, a.getReissueDate(), 10);
        CobolFormatUtil.writeAscii(raw, 108, CobolFormatUtil.formatZonedSigned(a.getCurrCycCredit(), 12, 2), 12);
        BigDecimal debit = (a.getCurrCycDebit() == null ? BigDecimal.ZERO : a.getCurrCycDebit())
                .setScale(2, RoundingMode.HALF_UP);
        long debitCents = debit.movePointRight(2).longValueExact();
        CobolFormatUtil.writeBytes(raw, 120, CobolFormatUtil.encodeComp(debitCents, 8));
        CobolFormatUtil.writeAscii(raw, 128, a.getAddrZip(), 10);
        CobolFormatUtil.writeAscii(raw, 138, a.getGroupId(), 10);
        return raw;
    }

    private byte[] encodeXrefRecord(CardXref x, long seq, String ts, String branch, String region) {
        byte[] raw = initHeader("X", seq, ts, branch, region);
        CobolFormatUtil.writeAscii(raw, 40, x.getCardNum(), 16);
        CobolFormatUtil.writeAscii(raw, 56, CobolFormatUtil.formatUnsigned(x.getCustId(), 9), 9);
        CobolFormatUtil.writeBytes(raw, 65, CobolFormatUtil.encodeComp(x.getAcctId() == null ? 0L : x.getAcctId(), 8));
        return raw;
    }

    private byte[] encodeTransactionRecord(Transaction t, long seq, String ts, String branch, String region) {
        byte[] raw = initHeader("T", seq, ts, branch, region);
        CobolFormatUtil.writeAscii(raw, 40, t.getTranId(), 16);
        CobolFormatUtil.writeAscii(raw, 56, t.getTranTypeCd(), 2);
        CobolFormatUtil.writeAscii(raw, 58, CobolFormatUtil.formatUnsigned(t.getTranCatCd(), 4), 4);
        CobolFormatUtil.writeAscii(raw, 62, t.getTranSource(), 10);
        CobolFormatUtil.writeAscii(raw, 72, t.getTranDesc(), 100);
        CobolFormatUtil.writeBytes(raw, 172, CobolFormatUtil.encodeComp3(t.getTranAmt(), 11, 2, true));
        CobolFormatUtil.writeBytes(raw, 178,
                CobolFormatUtil.encodeComp(t.getMerchantId() == null ? 0L : t.getMerchantId(), 4));
        CobolFormatUtil.writeAscii(raw, 182, t.getMerchantName(), 50);
        CobolFormatUtil.writeAscii(raw, 232, t.getMerchantCity(), 50);
        CobolFormatUtil.writeAscii(raw, 282, t.getMerchantZip(), 10);
        CobolFormatUtil.writeAscii(raw, 292, t.getCardNum(), 16);
        CobolFormatUtil.writeAscii(raw, 308, t.getOrigTs(), 26);
        CobolFormatUtil.writeAscii(raw, 334, t.getProcTs(), 26);
        return raw;
    }

    private byte[] encodeCardRecord(Card d, long seq, String ts, String branch, String region) {
        byte[] raw = initHeader("D", seq, ts, branch, region);
        CobolFormatUtil.writeAscii(raw, 40, d.getCardNum(), 16);
        CobolFormatUtil.writeBytes(raw, 56, CobolFormatUtil.encodeComp(d.getAcctId() == null ? 0L : d.getAcctId(), 8));
        CobolFormatUtil.writeBytes(raw, 64, CobolFormatUtil.encodeComp(d.getCvvCd() == null ? 0 : d.getCvvCd(), 2));
        CobolFormatUtil.writeAscii(raw, 66, d.getEmbossedName(), 50);
        CobolFormatUtil.writeAscii(raw, 116, d.getExpirationDate(), 10);
        CobolFormatUtil.writeAscii(raw, 126, d.getActiveStatus(), 1);
        return raw;
    }
}
