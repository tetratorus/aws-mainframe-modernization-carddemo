package com.carddemo.online.transactions;

import com.carddemo.online.transactions.TransactionDtos.TransactionAddRequest;
import com.carddemo.online.transactions.TransactionDtos.TransactionAddResponse;
import com.carddemo.online.transactions.TransactionDtos.TransactionDetailDto;
import com.carddemo.online.transactions.TransactionDtos.TransactionLastTemplateDto;
import com.carddemo.online.transactions.TransactionDtos.TransactionListItemDto;
import com.carddemo.online.transactions.TransactionDtos.TransactionListResponse;
import com.carddemo.shared.entity.CardXref;
import com.carddemo.shared.entity.Transaction;
import com.carddemo.shared.repository.CardXrefRepository;
import com.carddemo.shared.util.DateUtil;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Port of COBOL CICS programs:
 * <ul>
 *   <li>{@code COTRN00C} (CT00): Transaction List with 10-row PF7/PF8 pagination and Tran ID search</li>
 *   <li>{@code COTRN01C} (CT01): Transaction View</li>
 *   <li>{@code COTRN02C} (CT02): Transaction Add with key/field validation, confirmation, and F5 Copy Last Tran</li>
 * </ul>
 */
@Service
public class TransactionOnlineService {

    public static final int PAGE_SIZE = 10;

    private static final Pattern DIGITS_ONLY = Pattern.compile("^\\d+$");
    private static final Pattern AMOUNT_PATTERN = Pattern.compile("^[+-]\\d{8}\\.\\d{2}$");
    private static final Pattern ISO_DATE_PATTERN = Pattern.compile("^\\d{4}-\\d{2}-\\d{2}$");

    private final OnlineTransactionRepository transactionRepository;
    private final CardXrefRepository cardXrefRepository;

    public TransactionOnlineService(
            OnlineTransactionRepository transactionRepository,
            CardXrefRepository cardXrefRepository
    ) {
        this.transactionRepository = transactionRepository;
        this.cardXrefRepository = cardXrefRepository;
    }

    /**
     * COTRN00C: List Transactions (10 per page) supporting INITIAL/SEARCH, NEXT (PF8), and PREV (PF7).
     */
    @Transactional(readOnly = true)
    public TransactionListResponse listTransactions(
            String searchTranId,
            String direction,
            String cursor,
            Integer pageNum,
            Boolean hasNextPageHint
    ) {
        String dir = direction == null || direction.isBlank() ? "INITIAL" : direction.trim().toUpperCase();
        int currentPage = pageNum != null && pageNum > 0 ? pageNum : 1;

        return switch (dir) {
            case "NEXT" -> pageForward(cursor, currentPage, hasNextPageHint);
            case "PREV" -> pageBackward(cursor, currentPage);
            default -> searchOrInitial(searchTranId);
        };
    }

    private TransactionListResponse searchOrInitial(String searchTranId) {
        String startKey = null;
        if (searchTranId != null && !searchTranId.isBlank()) {
            String trimmed = searchTranId.trim();
            if (!DIGITS_ONLY.matcher(trimmed).matches() || trimmed.length() > 16) {
                throw new OnlineTransactionsException(
                        HttpStatus.BAD_REQUEST,
                        "Tran ID must be Numeric ...",
                        "tranId"
                );
            }
            startKey = trimmed.length() < 16
                    ? "0".repeat(16 - trimmed.length()) + trimmed
                    : trimmed;
        }

        PageRequest limit = PageRequest.of(0, PAGE_SIZE + 1);
        List<Transaction> fetched = startKey == null
                ? transactionRepository.findAllByOrderByTranIdAsc(limit)
                : transactionRepository.findByTranIdGreaterThanEqualOrderByTranIdAsc(startKey, limit);

        if (fetched.isEmpty()) {
            return new TransactionListResponse(
                    List.of(),
                    0,
                    false,
                    false,
                    "",
                    "",
                    "You are at the top of the page..."
            );
        }

        boolean hasNext = fetched.size() > PAGE_SIZE;
        List<Transaction> pageItems = hasNext ? fetched.subList(0, PAGE_SIZE) : fetched;
        String message = hasNext ? "" : "You have reached the bottom of the page...";

        return buildListResponse(pageItems, 1, hasNext, false, message);
    }

    private TransactionListResponse pageForward(String lastTranId, int currentPage, Boolean hasNextPageHint) {
        if (Boolean.FALSE.equals(hasNextPageHint)) {
            throw new OnlineTransactionsException(
                    HttpStatus.BAD_REQUEST,
                    "You are already at the bottom of the page..."
            );
        }
        if (lastTranId == null || lastTranId.isBlank()) {
            throw new OnlineTransactionsException(
                    HttpStatus.BAD_REQUEST,
                    "You are already at the bottom of the page..."
            );
        }

        PageRequest limit = PageRequest.of(0, PAGE_SIZE + 1);
        List<Transaction> fetched = transactionRepository.findByTranIdGreaterThanOrderByTranIdAsc(
                lastTranId.trim(), limit
        );

        if (fetched.isEmpty()) {
            throw new OnlineTransactionsException(
                    HttpStatus.BAD_REQUEST,
                    "You are already at the bottom of the page..."
            );
        }

        boolean hasNext = fetched.size() > PAGE_SIZE;
        List<Transaction> pageItems = hasNext ? fetched.subList(0, PAGE_SIZE) : fetched;
        int nextPageNum = currentPage + 1;
        String message = hasNext ? "" : "You have reached the bottom of the page...";

        return buildListResponse(pageItems, nextPageNum, hasNext, nextPageNum > 1, message);
    }

    private TransactionListResponse pageBackward(String firstTranId, int currentPage) {
        if (currentPage <= 1) {
            throw new OnlineTransactionsException(
                    HttpStatus.BAD_REQUEST,
                    "You are already at the top of the page..."
            );
        }
        if (firstTranId == null || firstTranId.isBlank()) {
            throw new OnlineTransactionsException(
                    HttpStatus.BAD_REQUEST,
                    "You are already at the top of the page..."
            );
        }

        PageRequest limit = PageRequest.of(0, PAGE_SIZE + 1);
        List<Transaction> fetchedDesc = transactionRepository.findByTranIdLessThanOrderByTranIdDesc(
                firstTranId.trim(), limit
        );

        if (fetchedDesc.isEmpty()) {
            throw new OnlineTransactionsException(
                    HttpStatus.BAD_REQUEST,
                    "You are already at the top of the page..."
            );
        }

        boolean hasMoreBefore = fetchedDesc.size() > PAGE_SIZE;
        List<Transaction> pageItems = new ArrayList<>(
                hasMoreBefore ? fetchedDesc.subList(0, PAGE_SIZE) : fetchedDesc
        );
        Collections.reverse(pageItems);

        int prevPageNum = hasMoreBefore && currentPage > 1 ? currentPage - 1 : 1;
        String message = hasMoreBefore ? "" : "You have reached the top of the page...";

        return buildListResponse(pageItems, prevPageNum, true, prevPageNum > 1, message);
    }

    /**
     * COTRN01C: View a single Transaction by ID.
     */
    @Transactional(readOnly = true)
    public TransactionDetailDto getTransaction(String tranId) {
        if (tranId == null || tranId.isBlank()) {
            throw new OnlineTransactionsException(
                    HttpStatus.BAD_REQUEST,
                    "Tran ID can NOT be empty...",
                    "tranId"
            );
        }
        String trimmed = tranId.trim();
        Transaction tx = transactionRepository.findById(trimmed)
                .orElseThrow(() -> new OnlineTransactionsException(
                        HttpStatus.NOT_FOUND,
                        "Transaction ID NOT found...",
                        "tranId"
                ));

        return toDetailDto(tx);
    }

    /**
     * COTRN02C (PF5): Copy Last Transaction Data.
     */
    @Transactional(readOnly = true)
    public TransactionLastTemplateDto getLastTransactionTemplate() {
        Transaction tx = transactionRepository.findTopByOrderByTranIdDesc()
                .orElseThrow(() -> new OnlineTransactionsException(
                        HttpStatus.NOT_FOUND,
                        "Transaction ID NOT found..."
                ));

        return new TransactionLastTemplateDto(
                safeStr(tx.getTranTypeCd()),
                tx.getTranCatCd() != null ? String.format("%04d", tx.getTranCatCd()) : "",
                safeStr(tx.getTranSource()),
                formatCobolAmount(tx.getTranAmt()),
                safeStr(tx.getTranDesc()),
                extractIsoDate(tx.getOrigTs()),
                extractIsoDate(tx.getProcTs()),
                tx.getMerchantId() != null ? String.valueOf(tx.getMerchantId()) : "",
                safeStr(tx.getMerchantName()),
                safeStr(tx.getMerchantCity()),
                safeStr(tx.getMerchantZip())
        );
    }

    /**
     * COTRN02C: Validate key fields, data fields, confirmation, and insert new Transaction.
     */
    @Transactional
    public TransactionAddResponse addTransaction(TransactionAddRequest req) {
        // 1. VALIDATE-INPUT-KEY-FIELDS
        ResolvedKey key = resolveAndValidateKey(req.acctId(), req.cardNum());

        // 2. VALIDATE-INPUT-DATA-FIELDS (empty checks in exact COBOL order)
        String tranTypeCd = requireNotBlank(req.tranTypeCd(), "Type CD can NOT be empty...", "tranTypeCd");
        String tranCatCd = requireNotBlank(req.tranCatCd(), "Category CD can NOT be empty...", "tranCatCd");
        String tranSource = requireNotBlank(req.tranSource(), "Source can NOT be empty...", "tranSource");
        String tranDesc = requireNotBlank(req.tranDesc(), "Description can NOT be empty...", "tranDesc");
        String tranAmtRaw = requireNotBlank(req.tranAmt(), "Amount can NOT be empty...", "tranAmt");
        String origDate = requireNotBlank(req.origDate(), "Orig Date can NOT be empty...", "origDate");
        String procDate = requireNotBlank(req.procDate(), "Proc Date can NOT be empty...", "procDate");
        String merchantIdRaw = requireNotBlank(req.merchantId(), "Merchant ID can NOT be empty...", "merchantId");
        String merchantName = requireNotBlank(req.merchantName(), "Merchant Name can NOT be empty...", "merchantName");
        String merchantCity = requireNotBlank(req.merchantCity(), "Merchant City can NOT be empty...", "merchantCity");
        String merchantZip = requireNotBlank(req.merchantZip(), "Merchant Zip can NOT be empty...", "merchantZip");

        // Numeric checks for Type CD and Category CD
        if (!DIGITS_ONLY.matcher(tranTypeCd).matches() || tranTypeCd.length() > 2) {
            throw new OnlineTransactionsException(
                    HttpStatus.BAD_REQUEST,
                    "Type CD must be Numeric...",
                    "tranTypeCd"
            );
        }
        if (!DIGITS_ONLY.matcher(tranCatCd).matches() || tranCatCd.length() > 4) {
            throw new OnlineTransactionsException(
                    HttpStatus.BAD_REQUEST,
                    "Category CD must be Numeric...",
                    "tranCatCd"
            );
        }

        // Amount format check: -99999999.99 or +99999999.99
        if (!AMOUNT_PATTERN.matcher(tranAmtRaw).matches()) {
            throw new OnlineTransactionsException(
                    HttpStatus.BAD_REQUEST,
                    "Amount should be in format -99999999.99",
                    "tranAmt"
            );
        }

        // Date format checks: YYYY-MM-DD
        if (!ISO_DATE_PATTERN.matcher(origDate).matches()) {
            throw new OnlineTransactionsException(
                    HttpStatus.BAD_REQUEST,
                    "Orig Date should be in format YYYY-MM-DD",
                    "origDate"
            );
        }
        if (!ISO_DATE_PATTERN.matcher(procDate).matches()) {
            throw new OnlineTransactionsException(
                    HttpStatus.BAD_REQUEST,
                    "Proc Date should be in format YYYY-MM-DD",
                    "procDate"
            );
        }

        BigDecimal parsedAmt = new BigDecimal(tranAmtRaw).setScale(2, RoundingMode.HALF_UP);
        String formattedAmt = formatCobolAmount(parsedAmt);

        // CSUTLDTC calendar validation via DateUtil.validateDate
        DateUtil.DateValidationResult origValidation = DateUtil.validateDate(origDate, "YYYY-MM-DD");
        if (origValidation.severity() != 0 && origValidation.msgNo() != 2513) {
            throw new OnlineTransactionsException(
                    HttpStatus.BAD_REQUEST,
                    "Orig Date - Not a valid date...",
                    "origDate"
            );
        }
        DateUtil.DateValidationResult procValidation = DateUtil.validateDate(procDate, "YYYY-MM-DD");
        if (procValidation.severity() != 0 && procValidation.msgNo() != 2513) {
            throw new OnlineTransactionsException(
                    HttpStatus.BAD_REQUEST,
                    "Proc Date - Not a valid date...",
                    "procDate"
            );
        }

        // Merchant ID numeric check
        if (!DIGITS_ONLY.matcher(merchantIdRaw).matches() || merchantIdRaw.length() > 9) {
            throw new OnlineTransactionsException(
                    HttpStatus.BAD_REQUEST,
                    "Merchant ID must be Numeric...",
                    "merchantId"
            );
        }

        // 3. CONFIRM evaluation
        String confirm = req.confirm() == null ? "" : req.confirm().trim();
        if (confirm.isEmpty() || "N".equalsIgnoreCase(confirm)) {
            return new TransactionAddResponse(
                    false,
                    true,
                    null,
                    key.acctIdFormatted(),
                    key.cardNum(),
                    formattedAmt,
                    "Confirm to add this transaction..."
            );
        }
        if (!"Y".equalsIgnoreCase(confirm)) {
            throw new OnlineTransactionsException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid value. Valid values are (Y/N)...",
                    "confirm"
            );
        }

        // 4. ADD-TRANSACTION: generate next 16-digit TRAN-ID
        String nextTranId = generateNextTranId();
        if (transactionRepository.existsById(nextTranId)) {
            throw new OnlineTransactionsException(
                    HttpStatus.CONFLICT,
                    "Tran ID already exist...",
                    "tranId"
            );
        }

        Transaction tx = new Transaction();
        tx.setTranId(nextTranId);
        tx.setTranTypeCd(tranTypeCd.length() == 1 ? "0" + tranTypeCd : tranTypeCd);
        tx.setTranCatCd(Integer.parseInt(tranCatCd));
        tx.setTranSource(truncate(tranSource, 10));
        tx.setTranDesc(truncate(tranDesc, 100));
        tx.setTranAmt(parsedAmt);
        tx.setCardNum(key.cardNum());
        tx.setMerchantId(Long.parseLong(merchantIdRaw));
        tx.setMerchantName(truncate(merchantName, 50));
        tx.setMerchantCity(truncate(merchantCity, 50));
        tx.setMerchantZip(truncate(merchantZip, 10));
        tx.setOrigTs(origDate);
        tx.setProcTs(procDate);

        transactionRepository.save(tx);

        String successMessage = "Transaction added successfully.  Your Tran ID is " + nextTranId + ".";
        return new TransactionAddResponse(
                true,
                false,
                nextTranId,
                key.acctIdFormatted(),
                key.cardNum(),
                formattedAmt,
                successMessage
        );
    }

    public String generateNextTranId() {
        long maxId = transactionRepository.findTopByOrderByTranIdDesc()
                .map(Transaction::getTranId)
                .map(String::trim)
                .filter(s -> DIGITS_ONLY.matcher(s).matches())
                .map(Long::parseLong)
                .orElse(0L);
        return String.format("%016d", maxId + 1L);
    }

    private ResolvedKey resolveAndValidateKey(String acctIdRaw, String cardNumRaw) {
        String acctTrimmed = acctIdRaw == null ? "" : acctIdRaw.trim();
        String cardTrimmed = cardNumRaw == null ? "" : cardNumRaw.trim();

        if (!acctTrimmed.isEmpty()) {
            if (!DIGITS_ONLY.matcher(acctTrimmed).matches() || acctTrimmed.length() > 11) {
                throw new OnlineTransactionsException(
                        HttpStatus.BAD_REQUEST,
                        "Account ID must be Numeric...",
                        "acctId"
                );
            }
            long acctId = Long.parseLong(acctTrimmed);
            List<CardXref> xrefs = cardXrefRepository.findByAcctId(acctId);
            if (xrefs.isEmpty()) {
                throw new OnlineTransactionsException(
                        HttpStatus.NOT_FOUND,
                        "Account ID NOT found...",
                        "acctId"
                );
            }
            CardXref xref = xrefs.get(0);
            return new ResolvedKey(String.format("%011d", xref.getAcctId()), xref.getCardNum());
        }

        if (!cardTrimmed.isEmpty()) {
            if (!DIGITS_ONLY.matcher(cardTrimmed).matches() || cardTrimmed.length() > 16) {
                throw new OnlineTransactionsException(
                        HttpStatus.BAD_REQUEST,
                        "Card Number must be Numeric...",
                        "cardNum"
                );
            }
            String paddedCard = cardTrimmed.length() < 16
                    ? "0".repeat(16 - cardTrimmed.length()) + cardTrimmed
                    : cardTrimmed;
            CardXref xref = cardXrefRepository.findById(paddedCard)
                    .orElseThrow(() -> new OnlineTransactionsException(
                            HttpStatus.NOT_FOUND,
                            "Card Number NOT found...",
                            "cardNum"
                    ));
            return new ResolvedKey(String.format("%011d", xref.getAcctId()), xref.getCardNum());
        }

        throw new OnlineTransactionsException(
                HttpStatus.BAD_REQUEST,
                "Account or Card Number must be entered...",
                "acctId"
        );
    }

    private record ResolvedKey(String acctIdFormatted, String cardNum) {
    }

    private TransactionListResponse buildListResponse(
            List<Transaction> pageItems,
            int pageNum,
            boolean hasNext,
            boolean hasPrev,
            String message
    ) {
        List<TransactionListItemDto> dtos = pageItems.stream()
                .map(TransactionOnlineService::toListItemDto)
                .toList();
        String firstId = dtos.isEmpty() ? "" : dtos.get(0).tranId();
        String lastId = dtos.isEmpty() ? "" : dtos.get(dtos.size() - 1).tranId();
        return new TransactionListResponse(dtos, pageNum, hasNext, hasPrev, firstId, lastId, message);
    }

    public static TransactionListItemDto toListItemDto(Transaction tx) {
        return new TransactionListItemDto(
                tx.getTranId(),
                formatDisplayDate(tx.getOrigTs()),
                safeStr(tx.getTranDesc()),
                tx.getTranAmt(),
                formatCobolAmount(tx.getTranAmt()),
                safeStr(tx.getCardNum())
        );
    }

    private static TransactionDetailDto toDetailDto(Transaction tx) {
        return new TransactionDetailDto(
                tx.getTranId(),
                safeStr(tx.getCardNum()),
                safeStr(tx.getTranTypeCd()),
                tx.getTranCatCd(),
                safeStr(tx.getTranSource()),
                tx.getTranAmt(),
                formatCobolAmount(tx.getTranAmt()),
                safeStr(tx.getTranDesc()),
                safeStr(tx.getOrigTs()),
                safeStr(tx.getProcTs()),
                tx.getMerchantId(),
                safeStr(tx.getMerchantName()),
                safeStr(tx.getMerchantCity()),
                safeStr(tx.getMerchantZip())
        );
    }

    /**
     * Formats amount matching COBOL {@code PIC +99999999.99} (e.g. {@code +00000504.77} or {@code -00000919.00}).
     */
    public static String formatCobolAmount(BigDecimal amount) {
        if (amount == null) {
            return "+00000000.00";
        }
        BigDecimal scaled = amount.setScale(2, RoundingMode.HALF_UP);
        char sign = scaled.signum() < 0 ? '-' : '+';
        BigDecimal abs = scaled.abs();
        String digits = String.format("%011.2f", abs);
        return sign + digits;
    }

    /**
     * Formats timestamp {@code YYYY-MM-DD...} to COBOL {@code MM/DD/YY} (COTRN00C lines 384-388).
     */
    public static String formatDisplayDate(String origTs) {
        if (origTs == null || origTs.length() < 10) {
            return "00/00/00";
        }
        String yyyy = origTs.substring(0, 4);
        String mm = origTs.substring(5, 7);
        String dd = origTs.substring(8, 10);
        return mm + "/" + dd + "/" + yyyy.substring(2, 4);
    }

    private static String extractIsoDate(String ts) {
        if (ts == null) {
            return "";
        }
        String trimmed = ts.trim();
        return trimmed.length() >= 10 ? trimmed.substring(0, 10) : trimmed;
    }

    private static String requireNotBlank(String value, String errorMessage, String field) {
        if (value == null || value.isBlank()) {
            throw new OnlineTransactionsException(HttpStatus.BAD_REQUEST, errorMessage, field);
        }
        return value.trim();
    }

    private static String safeStr(String value) {
        return value == null ? "" : value.trim();
    }

    private static String truncate(String value, int maxLen) {
        if (value == null) {
            return "";
        }
        return value.length() <= maxLen ? value : value.substring(0, maxLen);
    }
}
