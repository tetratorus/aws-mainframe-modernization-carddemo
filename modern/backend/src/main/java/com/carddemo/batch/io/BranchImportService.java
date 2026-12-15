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
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Migrated COBOL batch program {@code CBIMPORT.cbl} (JCL {@code CBIMPORT.jcl}, copybook {@code CVEXPORT.cpy}).
 * Reads a 500-byte multi-record export file and splits it into normalized {@code CUSTOMER}, {@code ACCOUNT},
 * {@code CARD-XREF}, {@code TRANSACTION}, and {@code CARD} outputs, logging unknown record types
 * to {@code ERROUT} (132-byte error records). Optionally persists imported entities into the database.
 */
@Service
public class BranchImportService {

    public static final int EXPORT_RECLEN = BranchExportService.EXPORT_RECLEN;
    public static final int ERROR_RECLEN = 132;

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final DateTimeFormatter COBOL_CURRENT_DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmssSS");

    private final CustomerRepository customerRepository;
    private final AccountRepository accountRepository;
    private final CardXrefRepository cardXrefRepository;
    private final TransactionRepository transactionRepository;
    private final CardRepository cardRepository;

    public BranchImportService(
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

    public record ImportOutputPaths(
            Path customerOut,
            Path accountOut,
            Path xrefOut,
            Path transactionOut,
            Path cardOut,
            Path errorOut
    ) {
        public static ImportOutputPaths none() {
            return new ImportOutputPaths(null, null, null, null, null, null);
        }
    }

    public record ImportResult(
            String importDate,
            String importTime,
            int totalRecordsRead,
            int customersImported,
            int accountsImported,
            int xrefsImported,
            int transactionsImported,
            int cardsImported,
            int errorsWritten,
            int unknownRecordTypes,
            List<Customer> customers,
            List<Account> accounts,
            List<CardXref> xrefs,
            List<Transaction> transactions,
            List<Card> cards,
            List<String> errorRecords
    ) {
    }

    @Transactional
    public ImportResult execute(Path exportFile, ImportOutputPaths outputPaths, boolean persistToDatabase) {
        byte[] allBytes;
        try {
            allBytes = Files.readAllBytes(exportFile);
        } catch (IOException e) {
            throw new BatchIoException("CBIMPORT: Cannot open/read EXPORT-INPUT " + exportFile, e);
        }
        if (allBytes.length % EXPORT_RECLEN != 0) {
            throw new BatchIoException("CBIMPORT: Export file size " + allBytes.length
                    + " is not a multiple of " + EXPORT_RECLEN);
        }
        List<byte[]> rawRecords = new ArrayList<>(allBytes.length / EXPORT_RECLEN);
        for (int offset = 0; offset < allBytes.length; offset += EXPORT_RECLEN) {
            rawRecords.add(Arrays.copyOfRange(allBytes, offset, offset + EXPORT_RECLEN));
        }
        return execute(rawRecords, outputPaths, persistToDatabase, LocalDateTime.now());
    }

    @Transactional
    public ImportResult execute(
            List<byte[]> rawRecords,
            ImportOutputPaths outputPaths,
            boolean persistToDatabase,
            LocalDateTime importDateTime) {
        LocalDateTime now = importDateTime == null ? LocalDateTime.now() : importDateTime;
        ImportOutputPaths paths = outputPaths == null ? ImportOutputPaths.none() : outputPaths;

        String importDate = now.format(DATE_FMT);
        String importTime = now.format(TIME_FMT);

        List<Customer> customers = new ArrayList<>();
        List<Account> accounts = new ArrayList<>();
        List<CardXref> xrefs = new ArrayList<>();
        List<Transaction> transactions = new ArrayList<>();
        List<Card> cards = new ArrayList<>();
        List<String> errorRecords = new ArrayList<>();

        List<String> customerLines = new ArrayList<>();
        List<String> accountLines = new ArrayList<>();
        List<String> xrefLines = new ArrayList<>();
        List<String> transactionLines = new ArrayList<>();
        List<String> cardLines = new ArrayList<>();

        int totalRead = 0;
        int unknownCount = 0;

        for (byte[] raw : rawRecords) {
            if (raw == null || raw.length != EXPORT_RECLEN) {
                throw new BatchIoException("CBIMPORT: Invalid export record length: "
                        + (raw == null ? "null" : raw.length));
            }
            totalRead++;
            String recType = CobolFormatUtil.readAscii(raw, 0, 1);
            long seqNum = CobolFormatUtil.decodeCompUnsigned(raw, 27, 4);

            switch (recType) {
                case "C" -> {
                    Customer c = decodeCustomerRecord(raw);
                    customers.add(c);
                    customerLines.add(CobolFormatUtil.formatCustomerRecord(c));
                }
                case "A" -> {
                    Account a = decodeAccountRecord(raw);
                    accounts.add(a);
                    accountLines.add(CobolFormatUtil.formatAccountRecord(a));
                }
                case "X" -> {
                    CardXref x = decodeXrefRecord(raw);
                    xrefs.add(x);
                    xrefLines.add(CobolFormatUtil.formatCardXrefRecord(x));
                }
                case "T" -> {
                    Transaction t = decodeTransactionRecord(raw);
                    transactions.add(t);
                    transactionLines.add(CobolFormatUtil.formatTransactionRecord(t));
                }
                case "D" -> {
                    Card d = decodeCardRecord(raw);
                    cards.add(d);
                    cardLines.add(CobolFormatUtil.formatCardRecord(d));
                }
                default -> {
                    unknownCount++;
                    errorRecords.add(formatErrorRecord(now, recType, seqNum));
                }
            }
        }

        if (persistToDatabase) {
            if (!customers.isEmpty()) {
                customerRepository.saveAll(customers);
            }
            if (!accounts.isEmpty()) {
                accountRepository.saveAll(accounts);
            }
            if (!xrefs.isEmpty()) {
                cardXrefRepository.saveAll(xrefs);
            }
            if (!transactions.isEmpty()) {
                transactionRepository.saveAll(transactions);
            }
            if (!cards.isEmpty()) {
                cardRepository.saveAll(cards);
            }
        }

        writeLines(paths.customerOut(), customerLines);
        writeLines(paths.accountOut(), accountLines);
        writeLines(paths.xrefOut(), xrefLines);
        writeLines(paths.transactionOut(), transactionLines);
        writeLines(paths.cardOut(), cardLines);
        writeLines(paths.errorOut(), errorRecords);

        return new ImportResult(
                importDate,
                importTime,
                totalRead,
                customers.size(),
                accounts.size(),
                xrefs.size(),
                transactions.size(),
                cards.size(),
                errorRecords.size(),
                unknownCount,
                List.copyOf(customers),
                List.copyOf(accounts),
                List.copyOf(xrefs),
                List.copyOf(transactions),
                List.copyOf(cards),
                List.copyOf(errorRecords)
        );
    }

    private Customer decodeCustomerRecord(byte[] raw) {
        Customer c = new Customer();
        c.setCustId(CobolFormatUtil.decodeCompUnsigned(raw, 40, 4));
        c.setFirstName(CobolFormatUtil.readAsciiTrimmed(raw, 44, 25));
        c.setMiddleName(CobolFormatUtil.readAsciiTrimmed(raw, 69, 25));
        c.setLastName(CobolFormatUtil.readAsciiTrimmed(raw, 94, 25));
        c.setAddrLine1(CobolFormatUtil.readAsciiTrimmed(raw, 119, 50));
        c.setAddrLine2(CobolFormatUtil.readAsciiTrimmed(raw, 169, 50));
        c.setAddrLine3(CobolFormatUtil.readAsciiTrimmed(raw, 219, 50));
        c.setAddrStateCd(CobolFormatUtil.readAsciiTrimmed(raw, 269, 2));
        c.setAddrCountryCd(CobolFormatUtil.readAsciiTrimmed(raw, 271, 3));
        c.setAddrZip(CobolFormatUtil.readAsciiTrimmed(raw, 274, 10));
        c.setPhoneNum1(CobolFormatUtil.readAsciiTrimmed(raw, 284, 15));
        c.setPhoneNum2(CobolFormatUtil.readAsciiTrimmed(raw, 299, 15));
        String ssnStr = CobolFormatUtil.readAsciiTrimmed(raw, 314, 9);
        c.setSsn(ssnStr.isEmpty() ? null : Long.parseLong(ssnStr));
        c.setGovtIssuedId(CobolFormatUtil.readAsciiTrimmed(raw, 323, 20));
        c.setDobYyyyMmDd(CobolFormatUtil.readAsciiTrimmed(raw, 343, 10));
        c.setEftAccountId(CobolFormatUtil.readAsciiTrimmed(raw, 353, 10));
        c.setPriCardHolderInd(CobolFormatUtil.readAsciiTrimmed(raw, 363, 1));
        c.setFicoCreditScore(CobolFormatUtil.decodeComp3(raw, 364, 2, 0).intValueExact());
        return c;
    }

    private Account decodeAccountRecord(byte[] raw) {
        Account a = new Account();
        a.setAcctId(Long.parseLong(CobolFormatUtil.readAsciiTrimmed(raw, 40, 11)));
        a.setActiveStatus(CobolFormatUtil.readAsciiTrimmed(raw, 51, 1));
        a.setCurrBal(CobolFormatUtil.decodeComp3(raw, 52, 7, 2));
        a.setCreditLimit(CobolFormatUtil.parseZonedSigned(CobolFormatUtil.readAscii(raw, 59, 12), 2));
        a.setCashCreditLimit(CobolFormatUtil.decodeComp3(raw, 71, 7, 2));
        a.setOpenDate(CobolFormatUtil.readAsciiTrimmed(raw, 78, 10));
        a.setExpirationDate(CobolFormatUtil.readAsciiTrimmed(raw, 88, 10));
        a.setReissueDate(CobolFormatUtil.readAsciiTrimmed(raw, 98, 10));
        a.setCurrCycCredit(CobolFormatUtil.parseZonedSigned(CobolFormatUtil.readAscii(raw, 108, 12), 2));
        long debitCents = CobolFormatUtil.decodeCompSigned(raw, 120, 8);
        a.setCurrCycDebit(BigDecimal.valueOf(debitCents, 2));
        a.setAddrZip(CobolFormatUtil.readAsciiTrimmed(raw, 128, 10));
        a.setGroupId(CobolFormatUtil.readAsciiTrimmed(raw, 138, 10));
        return a;
    }

    private CardXref decodeXrefRecord(byte[] raw) {
        return new CardXref(
                CobolFormatUtil.readAsciiTrimmed(raw, 40, 16),
                Long.parseLong(CobolFormatUtil.readAsciiTrimmed(raw, 56, 9)),
                CobolFormatUtil.decodeCompUnsigned(raw, 65, 8)
        );
    }

    private Transaction decodeTransactionRecord(byte[] raw) {
        Transaction t = new Transaction();
        t.setTranId(CobolFormatUtil.readAsciiTrimmed(raw, 40, 16));
        t.setTranTypeCd(CobolFormatUtil.readAsciiTrimmed(raw, 56, 2));
        t.setTranCatCd(Integer.parseInt(CobolFormatUtil.readAsciiTrimmed(raw, 58, 4)));
        t.setTranSource(CobolFormatUtil.readAsciiTrimmed(raw, 62, 10));
        t.setTranDesc(CobolFormatUtil.readAsciiTrimmed(raw, 72, 100));
        t.setTranAmt(CobolFormatUtil.decodeComp3(raw, 172, 6, 2));
        t.setMerchantId(CobolFormatUtil.decodeCompUnsigned(raw, 178, 4));
        t.setMerchantName(CobolFormatUtil.readAsciiTrimmed(raw, 182, 50));
        t.setMerchantCity(CobolFormatUtil.readAsciiTrimmed(raw, 232, 50));
        t.setMerchantZip(CobolFormatUtil.readAsciiTrimmed(raw, 282, 10));
        t.setCardNum(CobolFormatUtil.readAsciiTrimmed(raw, 292, 16));
        t.setOrigTs(CobolFormatUtil.readAsciiTrimmed(raw, 308, 26));
        t.setProcTs(CobolFormatUtil.readAsciiTrimmed(raw, 334, 26));
        return t;
    }

    private Card decodeCardRecord(byte[] raw) {
        Card d = new Card();
        d.setCardNum(CobolFormatUtil.readAsciiTrimmed(raw, 40, 16));
        d.setAcctId(CobolFormatUtil.decodeCompUnsigned(raw, 56, 8));
        d.setCvvCd((int) CobolFormatUtil.decodeCompUnsigned(raw, 64, 2));
        d.setEmbossedName(CobolFormatUtil.readAsciiTrimmed(raw, 66, 50));
        d.setExpirationDate(CobolFormatUtil.readAsciiTrimmed(raw, 116, 10));
        d.setActiveStatus(CobolFormatUtil.readAsciiTrimmed(raw, 126, 1));
        return d;
    }

    private String formatErrorRecord(LocalDateTime now, String recType, long seqNum) {
        String errTimestamp = CobolFormatUtil.formatAlpha(now.format(COBOL_CURRENT_DATE_FMT), 26);
        String line = errTimestamp
                + "|"
                + CobolFormatUtil.formatAlpha(recType, 1)
                + "|"
                + CobolFormatUtil.formatUnsigned(seqNum, 7)
                + "|"
                + CobolFormatUtil.formatAlpha("Unknown record type encountered", 50);
        return CobolFormatUtil.formatAlpha(line, ERROR_RECLEN);
    }

    private void writeLines(Path path, List<String> lines) {
        if (path == null) {
            return;
        }
        try {
            if (path.getParent() != null) {
                Files.createDirectories(path.getParent());
            }
            Files.write(path, lines, StandardCharsets.ISO_8859_1);
        } catch (IOException e) {
            throw new BatchIoException("CBIMPORT: Error writing output file " + path, e);
        }
    }
}
