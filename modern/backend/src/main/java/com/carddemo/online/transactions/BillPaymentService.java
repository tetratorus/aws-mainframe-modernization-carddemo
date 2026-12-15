package com.carddemo.online.transactions;

import com.carddemo.online.transactions.TransactionDtos.BillPaymentLookupResponse;
import com.carddemo.online.transactions.TransactionDtos.BillPaymentRequest;
import com.carddemo.online.transactions.TransactionDtos.BillPaymentResponse;
import com.carddemo.shared.entity.Account;
import com.carddemo.shared.entity.CardXref;
import com.carddemo.shared.entity.Transaction;
import com.carddemo.shared.repository.AccountRepository;
import com.carddemo.shared.repository.CardXrefRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Port of COBOL CICS program {@code COBIL00C} (CB00): Bill Payment.
 * Pays account balance in full, inserts an online bill payment transaction, and zeroes the account balance.
 */
@Service
public class BillPaymentService {

    private static final Pattern DIGITS_ONLY = Pattern.compile("^\\d+$");
    private static final DateTimeFormatter COBOL_TS_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final AccountRepository accountRepository;
    private final CardXrefRepository cardXrefRepository;
    private final OnlineTransactionRepository transactionRepository;
    private final TransactionOnlineService transactionOnlineService;

    public BillPaymentService(
            AccountRepository accountRepository,
            CardXrefRepository cardXrefRepository,
            OnlineTransactionRepository transactionRepository,
            TransactionOnlineService transactionOnlineService
    ) {
        this.accountRepository = accountRepository;
        this.cardXrefRepository = cardXrefRepository;
        this.transactionRepository = transactionRepository;
        this.transactionOnlineService = transactionOnlineService;
    }

    @Transactional(readOnly = true)
    public BillPaymentLookupResponse lookupAccount(String acctIdRaw) {
        Account account = loadAccount(acctIdRaw);
        BigDecimal balance = account.getCurrBal() == null ? BigDecimal.ZERO : account.getCurrBal();
        boolean payable = balance.compareTo(BigDecimal.ZERO) > 0;
        String message = payable
                ? "Confirm to make a bill payment..."
                : "You have nothing to pay...";

        return new BillPaymentLookupResponse(
                String.format("%011d", account.getAcctId()),
                balance,
                formatCurrBal(balance),
                payable,
                message
        );
    }

    @Transactional
    public BillPaymentResponse processBillPayment(BillPaymentRequest request) {
        String acctIdRaw = request.acctId() == null ? "" : request.acctId().trim();
        if (acctIdRaw.isEmpty()) {
            throw new OnlineTransactionsException(
                    HttpStatus.BAD_REQUEST,
                    "Acct ID can NOT be empty...",
                    "acctId"
            );
        }

        String confirm = request.confirm() == null ? "" : request.confirm().trim();
        if ("N".equalsIgnoreCase(confirm)) {
            return new BillPaymentResponse(
                    false,
                    false,
                    true,
                    "",
                    BigDecimal.ZERO,
                    "",
                    null,
                    ""
            );
        }

        boolean confirmedPay = false;
        if ("Y".equalsIgnoreCase(confirm)) {
            confirmedPay = true;
        } else if (!confirm.isEmpty()) {
            throw new OnlineTransactionsException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid value. Valid values are (Y/N)...",
                    "confirm"
            );
        }

        Account account = loadAccount(acctIdRaw);
        BigDecimal currBal = account.getCurrBal() == null ? BigDecimal.ZERO : account.getCurrBal();
        String acctIdFormatted = String.format("%011d", account.getAcctId());

        if (currBal.compareTo(BigDecimal.ZERO) <= 0) {
            throw new OnlineTransactionsException(
                    HttpStatus.BAD_REQUEST,
                    "You have nothing to pay...",
                    "acctId"
            );
        }

        if (!confirmedPay) {
            return new BillPaymentResponse(
                    false,
                    true,
                    false,
                    acctIdFormatted,
                    currBal,
                    formatCurrBal(currBal),
                    null,
                    "Confirm to make a bill payment..."
            );
        }

        // Confirmed payment: lookup card_xref, generate next TRAN-ID, insert payment transaction, update account balance
        List<CardXref> xrefs = cardXrefRepository.findByAcctId(account.getAcctId());
        if (xrefs.isEmpty()) {
            throw new OnlineTransactionsException(
                    HttpStatus.NOT_FOUND,
                    "Account ID NOT found...",
                    "acctId"
            );
        }
        String cardNum = xrefs.get(0).getCardNum();

        String nextTranId = transactionOnlineService.generateNextTranId();
        if (transactionRepository.existsById(nextTranId)) {
            throw new OnlineTransactionsException(
                    HttpStatus.CONFLICT,
                    "Tran ID already exist...",
                    "acctId"
            );
        }

        String timestamp = LocalDateTime.now().format(COBOL_TS_FORMATTER) + ".000000";

        Transaction paymentTx = new Transaction();
        paymentTx.setTranId(nextTranId);
        paymentTx.setTranTypeCd("02");
        paymentTx.setTranCatCd(2);
        paymentTx.setTranSource("POS TERM");
        paymentTx.setTranDesc("BILL PAYMENT - ONLINE");
        paymentTx.setTranAmt(currBal);
        paymentTx.setCardNum(cardNum);
        paymentTx.setMerchantId(999999999L);
        paymentTx.setMerchantName("BILL PAYMENT");
        paymentTx.setMerchantCity("N/A");
        paymentTx.setMerchantZip("N/A");
        paymentTx.setOrigTs(timestamp);
        paymentTx.setProcTs(timestamp);

        transactionRepository.save(paymentTx);

        BigDecimal newBalance = currBal.subtract(paymentTx.getTranAmt()).setScale(2, RoundingMode.HALF_UP);
        account.setCurrBal(newBalance);
        accountRepository.save(account);

        String successMessage = "Payment successful.  Your Transaction ID is " + nextTranId + ".";
        return new BillPaymentResponse(
                true,
                false,
                false,
                acctIdFormatted,
                newBalance,
                formatCurrBal(newBalance),
                nextTranId,
                successMessage
        );
    }

    private Account loadAccount(String acctIdRaw) {
        if (acctIdRaw == null || acctIdRaw.isBlank()) {
            throw new OnlineTransactionsException(
                    HttpStatus.BAD_REQUEST,
                    "Acct ID can NOT be empty...",
                    "acctId"
            );
        }
        String trimmed = acctIdRaw.trim();
        if (!DIGITS_ONLY.matcher(trimmed).matches() || trimmed.length() > 11) {
            throw new OnlineTransactionsException(
                    HttpStatus.NOT_FOUND,
                    "Account ID NOT found...",
                    "acctId"
            );
        }
        long acctId = Long.parseLong(trimmed);
        return accountRepository.findById(acctId)
                .orElseThrow(() -> new OnlineTransactionsException(
                        HttpStatus.NOT_FOUND,
                        "Account ID NOT found...",
                        "acctId"
                ));
    }

    /**
     * Formats balance matching COBOL {@code PIC +9999999999.99}.
     */
    public static String formatCurrBal(BigDecimal balance) {
        if (balance == null) {
            return "+0000000000.00";
        }
        BigDecimal scaled = balance.setScale(2, RoundingMode.HALF_UP);
        char sign = scaled.signum() < 0 ? '-' : '+';
        return sign + String.format("%013.2f", scaled.abs());
    }
}
