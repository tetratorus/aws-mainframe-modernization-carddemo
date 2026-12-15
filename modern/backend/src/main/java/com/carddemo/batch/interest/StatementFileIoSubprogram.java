package com.carddemo.batch.interest;

import com.carddemo.shared.entity.Account;
import com.carddemo.shared.entity.CardXref;
import com.carddemo.shared.entity.Customer;
import com.carddemo.shared.entity.Transaction;
import com.carddemo.shared.repository.AccountRepository;
import com.carddemo.shared.repository.CardXrefRepository;
import com.carddemo.shared.repository.CustomerRepository;
import com.carddemo.shared.repository.TransactionRepository;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Port of COBOL batch subroutine {@code CBSTM03B.CBL}.
 *
 * <p>Provides stateful file-I/O sessions supporting the four DD names used by
 * {@code CBSTM03A.CBL}:
 * <ul>
 *   <li>{@code TRNXFILE} — sequential read sorted by {@code (card_num ASC, tran_id ASC)}
 *       matching {@code CREASTMT.JCL} {@code SORT FIELDS=(263,16,CH,A,1,16,CH,A)}</li>
 *   <li>{@code XREFFILE} — sequential read sorted by {@code card_num ASC}</li>
 *   <li>{@code CUSTFILE} — keyed random read by {@code cust_id}</li>
 *   <li>{@code ACCTFILE} — keyed random read by {@code acct_id}</li>
 * </ul>
 * Returns standard VSAM/COBOL file status codes ({@code "00"} OK, {@code "10"} EOF,
 * {@code "23"} record not found, {@code "41"} already open, {@code "42"} not open,
 * {@code "47"} read on closed file).
 */
@Component
public class StatementFileIoSubprogram {

    public static final String DD_TRNXFILE = "TRNXFILE";
    public static final String DD_XREFFILE = "XREFFILE";
    public static final String DD_CUSTFILE = "CUSTFILE";
    public static final String DD_ACCTFILE = "ACCTFILE";

    public static final char OPER_OPEN = 'O';
    public static final char OPER_CLOSE = 'C';
    public static final char OPER_READ = 'R';
    public static final char OPER_READ_KEYED = 'K';

    public static final String RC_OK = "00";
    public static final String RC_EOF = "10";
    public static final String RC_NOT_FOUND = "23";
    public static final String RC_ALREADY_OPEN = "41";
    public static final String RC_NOT_OPEN = "42";
    public static final String RC_READ_CLOSED = "47";

    private final TransactionRepository transactionRepository;
    private final CardXrefRepository cardXrefRepository;
    private final CustomerRepository customerRepository;
    private final AccountRepository accountRepository;

    public StatementFileIoSubprogram(
            TransactionRepository transactionRepository,
            CardXrefRepository cardXrefRepository,
            CustomerRepository customerRepository,
            AccountRepository accountRepository) {
        this.transactionRepository = transactionRepository;
        this.cardXrefRepository = cardXrefRepository;
        this.customerRepository = customerRepository;
        this.accountRepository = accountRepository;
    }

    public IoSession openSession() {
        return new IoSession();
    }

    /**
     * Mirrors {@code LK-M03B-AREA} linkage record passed between {@code CBSTM03A} and {@code CBSTM03B}.
     */
    public static final class M03bArea {
        private String dd;
        private char oper;
        private String rc = RC_OK;
        private String key;
        private int keyLen;
        private Transaction transaction;
        private CardXref cardXref;
        private Customer customer;
        private Account account;

        public String getDd() {
            return dd;
        }

        public void setDd(String dd) {
            this.dd = dd;
        }

        public char getOper() {
            return oper;
        }

        public void setOper(char oper) {
            this.oper = oper;
        }

        public String getRc() {
            return rc;
        }

        public void setRc(String rc) {
            this.rc = rc;
        }

        public String getKey() {
            return key;
        }

        public void setKey(String key) {
            this.key = key;
        }

        public int getKeyLen() {
            return keyLen;
        }

        public void setKeyLen(int keyLen) {
            this.keyLen = keyLen;
        }

        public Transaction getTransaction() {
            return transaction;
        }

        public void setTransaction(Transaction transaction) {
            this.transaction = transaction;
        }

        public CardXref getCardXref() {
            return cardXref;
        }

        public void setCardXref(CardXref cardXref) {
            this.cardXref = cardXref;
        }

        public Customer getCustomer() {
            return customer;
        }

        public void setCustomer(Customer customer) {
            this.customer = customer;
        }

        public Account getAccount() {
            return account;
        }

        public void setAccount(Account account) {
            this.account = account;
        }

        public void clearPayload() {
            this.transaction = null;
            this.cardXref = null;
            this.customer = null;
            this.account = null;
        }
    }

    /**
     * Thread-safe per-execution I/O state holding file cursors for a single {@code CBSTM03A} run.
     */
    public final class IoSession {
        private List<Transaction> trnxRecords;
        private int trnxIndex;
        private boolean trnxOpen;

        private List<CardXref> xrefRecords;
        private int xrefIndex;
        private boolean xrefOpen;

        private boolean custOpen;
        private boolean acctOpen;

        public void call(M03bArea area) {
            if (area == null || area.getDd() == null) {
                return;
            }
            area.clearPayload();
            switch (area.getDd()) {
                case DD_TRNXFILE -> processTrnxFile(area);
                case DD_XREFFILE -> processXrefFile(area);
                case DD_CUSTFILE -> processCustFile(area);
                case DD_ACCTFILE -> processAcctFile(area);
                default -> {
                    // Matches WHEN OTHER -> GO TO 9999-GOBACK
                }
            }
        }

        private void processTrnxFile(M03bArea area) {
            switch (area.getOper()) {
                case OPER_OPEN -> {
                    if (trnxOpen) {
                        area.setRc(RC_ALREADY_OPEN);
                        return;
                    }
                    trnxRecords = transactionRepository.findAll().stream()
                            .sorted(Comparator
                                    .comparing(Transaction::getCardNum)
                                    .thenComparing(Transaction::getTranId))
                            .toList();
                    trnxIndex = 0;
                    trnxOpen = true;
                    area.setRc(RC_OK);
                }
                case OPER_READ -> {
                    if (!trnxOpen) {
                        area.setRc(RC_READ_CLOSED);
                        return;
                    }
                    if (trnxIndex >= trnxRecords.size()) {
                        area.setRc(RC_EOF);
                        return;
                    }
                    area.setTransaction(trnxRecords.get(trnxIndex++));
                    area.setRc(RC_OK);
                }
                case OPER_CLOSE -> {
                    if (!trnxOpen) {
                        area.setRc(RC_NOT_OPEN);
                        return;
                    }
                    trnxOpen = false;
                    trnxRecords = null;
                    area.setRc(RC_OK);
                }
                default -> area.setRc(RC_OK);
            }
        }

        private void processXrefFile(M03bArea area) {
            switch (area.getOper()) {
                case OPER_OPEN -> {
                    if (xrefOpen) {
                        area.setRc(RC_ALREADY_OPEN);
                        return;
                    }
                    xrefRecords = cardXrefRepository.findAll().stream()
                            .sorted(Comparator.comparing(CardXref::getCardNum))
                            .toList();
                    xrefIndex = 0;
                    xrefOpen = true;
                    area.setRc(RC_OK);
                }
                case OPER_READ -> {
                    if (!xrefOpen) {
                        area.setRc(RC_READ_CLOSED);
                        return;
                    }
                    if (xrefIndex >= xrefRecords.size()) {
                        area.setRc(RC_EOF);
                        return;
                    }
                    area.setCardXref(xrefRecords.get(xrefIndex++));
                    area.setRc(RC_OK);
                }
                case OPER_CLOSE -> {
                    if (!xrefOpen) {
                        area.setRc(RC_NOT_OPEN);
                        return;
                    }
                    xrefOpen = false;
                    xrefRecords = null;
                    area.setRc(RC_OK);
                }
                default -> area.setRc(RC_OK);
            }
        }

        private void processCustFile(M03bArea area) {
            switch (area.getOper()) {
                case OPER_OPEN -> {
                    if (custOpen) {
                        area.setRc(RC_ALREADY_OPEN);
                        return;
                    }
                    custOpen = true;
                    area.setRc(RC_OK);
                }
                case OPER_READ_KEYED -> {
                    if (!custOpen) {
                        area.setRc(RC_READ_CLOSED);
                        return;
                    }
                    Long custId = parseNumericKey(area.getKey(), area.getKeyLen());
                    if (custId == null) {
                        area.setRc(RC_NOT_FOUND);
                        return;
                    }
                    Optional<Customer> found = customerRepository.findById(custId);
                    if (found.isPresent()) {
                        area.setCustomer(found.get());
                        area.setRc(RC_OK);
                    } else {
                        area.setRc(RC_NOT_FOUND);
                    }
                }
                case OPER_CLOSE -> {
                    if (!custOpen) {
                        area.setRc(RC_NOT_OPEN);
                        return;
                    }
                    custOpen = false;
                    area.setRc(RC_OK);
                }
                default -> area.setRc(RC_OK);
            }
        }

        private void processAcctFile(M03bArea area) {
            switch (area.getOper()) {
                case OPER_OPEN -> {
                    if (acctOpen) {
                        area.setRc(RC_ALREADY_OPEN);
                        return;
                    }
                    acctOpen = true;
                    area.setRc(RC_OK);
                }
                case OPER_READ_KEYED -> {
                    if (!acctOpen) {
                        area.setRc(RC_READ_CLOSED);
                        return;
                    }
                    Long acctId = parseNumericKey(area.getKey(), area.getKeyLen());
                    if (acctId == null) {
                        area.setRc(RC_NOT_FOUND);
                        return;
                    }
                    Optional<Account> found = accountRepository.findById(acctId);
                    if (found.isPresent()) {
                        area.setAccount(found.get());
                        area.setRc(RC_OK);
                    } else {
                        area.setRc(RC_NOT_FOUND);
                    }
                }
                case OPER_CLOSE -> {
                    if (!acctOpen) {
                        area.setRc(RC_NOT_OPEN);
                        return;
                    }
                    acctOpen = false;
                    area.setRc(RC_OK);
                }
                default -> area.setRc(RC_OK);
            }
        }

        private static Long parseNumericKey(String key, int keyLen) {
            if (key == null) {
                return null;
            }
            String slice = keyLen > 0 && keyLen <= key.length() ? key.substring(0, keyLen) : key;
            String trimmed = slice.trim();
            if (trimmed.isEmpty()) {
                return null;
            }
            try {
                return Long.parseLong(trimmed);
            } catch (NumberFormatException ex) {
                return null;
            }
        }
    }
}
