package com.carddemo.online.accounts;

import com.carddemo.online.accounts.CardDtos.CardDetailResponse;
import com.carddemo.online.accounts.CardDtos.CardEditablePayload;
import com.carddemo.online.accounts.CardDtos.CardUpdateRequest;
import com.carddemo.shared.entity.Card;
import com.carddemo.shared.repository.CardRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Port of COBOL CICS program {@code COCRDUPC.cbl} (Transaction CCUP - Credit Card Update)
 * with exact COBOL field validation, no-change detection, and optimistic concurrency check.
 */
@Service
public class CardUpdateService {

    private final CardRepository cardRepository;

    public CardUpdateService(CardRepository cardRepository) {
        this.cardRepository = cardRepository;
    }

    @Transactional
    public CardDetailResponse updateCard(String cardNumRaw, CardUpdateRequest request) {
        if (request != null && request.acctId() != null && !request.acctId().isBlank()) {
            Optional<String> acctErr = AccountCardValidators.validateAccountNumberForView(request.acctId());
            if (acctErr.isPresent()) {
                throw new AccountCardException(HttpStatus.BAD_REQUEST, acctErr.get());
            }
        }

        Optional<String> cardErr = AccountCardValidators.validateRequiredCardNumber(cardNumRaw);
        if (cardErr.isPresent()) {
            throw new AccountCardException(HttpStatus.BAD_REQUEST, cardErr.get());
        }

        if (request == null || request.updated() == null) {
            throw new AccountCardException(HttpStatus.BAD_REQUEST, "Card update payload must be supplied.");
        }

        CardEditablePayload updated = request.updated();
        CardEditablePayload original = request.original();

        // 1. Field validation (COCRDUPC 1230-EDIT-NAME .. 1260-EDIT-EXPIRY-YEAR)
        Map<String, String> fieldErrors = validatePayload(updated);
        if (!fieldErrors.isEmpty()) {
            String firstMessage = fieldErrors.values().iterator().next();
            throw new AccountCardException(HttpStatus.BAD_REQUEST, firstMessage, fieldErrors);
        }

        // 2. No-change detection (COCRDUPC 1200-EDIT-MAP-INPUTS)
        if (original != null && payloadsEquivalent(original, updated)) {
            throw new AccountCardException(
                    HttpStatus.BAD_REQUEST,
                    "No change detected with respect to values fetched."
            );
        }

        // 3. Re-read from DB and check optimistic concurrency (COCRDUPC 9200-WRITE-PROCESSING / 9300-CHECK-CHANGE-IN-REC)
        String cardNum = cardNumRaw.trim();
        Card card = cardRepository.findById(cardNum)
                .orElseThrow(() -> new AccountCardException(
                        HttpStatus.NOT_FOUND,
                        "Did not find cards for this search condition"
                ));

        if (request.acctId() != null && !request.acctId().isBlank()) {
            long expectedAcctId = Long.parseLong(request.acctId().trim());
            if (!Long.valueOf(expectedAcctId).equals(card.getAcctId())) {
                throw new AccountCardException(
                        HttpStatus.NOT_FOUND,
                        "Did not find cards for this search condition"
                );
            }
        }

        CardEditablePayload currentDb = CardEditablePayload.fromEntity(card);
        if (original != null && !payloadsEquivalent(original, currentDb)) {
            CardDetailResponse refreshed = CardDetailResponse.of(
                    card,
                    "CCUP",
                    "COCRDUPC",
                    "Record changed by some one else. Please review"
            );
            throw new AccountCardException(
                    HttpStatus.CONFLICT,
                    "Record changed by some one else. Please review",
                    Map.of(),
                    refreshed
            );
        }

        // 4. Preserve original expiry day (YYYY-MM-DD) as in COCRDUPC
        String existingExp = card.getExpirationDate() == null ? "" : card.getExpirationDate().trim();
        String existingDay = existingExp.length() >= 10 ? existingExp.substring(8, 10) : "01";
        String paddedMonth = String.format("%02d", Integer.parseInt(updated.expiryMonth().trim()));
        String newExpDate = updated.expiryYear().trim() + "-" + paddedMonth + "-" + existingDay;

        card.setEmbossedName(updated.embossedName().trim());
        card.setActiveStatus(updated.activeStatus().trim().toUpperCase());
        card.setExpirationDate(newExpDate);

        cardRepository.save(card);

        return CardDetailResponse.of(card, "CCUP", "COCRDUPC", "Changes committed to database");
    }

    private Map<String, String> validatePayload(CardEditablePayload p) {
        Map<String, String> errors = new LinkedHashMap<>();
        AccountCardValidators.validateCardEmbossedName(p.embossedName())
                .ifPresent(msg -> errors.put("embossedName", msg));
        AccountCardValidators.validateCardActiveStatus(p.activeStatus())
                .ifPresent(msg -> errors.put("activeStatus", msg));
        AccountCardValidators.validateCardExpiryMonth(p.expiryMonth())
                .ifPresent(msg -> errors.put("expiryMonth", msg));
        AccountCardValidators.validateCardExpiryYear(p.expiryYear())
                .ifPresent(msg -> errors.put("expiryYear", msg));
        return errors;
    }

    private boolean payloadsEquivalent(CardEditablePayload a, CardEditablePayload b) {
        return eqIgnoreCase(a.embossedName(), b.embossedName())
                && eqIgnoreCase(a.activeStatus(), b.activeStatus())
                && eqInt(a.expiryMonth(), b.expiryMonth())
                && eqInt(a.expiryYear(), b.expiryYear());
    }

    private boolean eqIgnoreCase(String a, String b) {
        String sa = a == null ? "" : a.trim();
        String sb = b == null ? "" : b.trim();
        return sa.equalsIgnoreCase(sb);
    }

    private boolean eqInt(String a, String b) {
        try {
            int ia = a == null || a.isBlank() ? -1 : Integer.parseInt(a.trim());
            int ib = b == null || b.isBlank() ? -1 : Integer.parseInt(b.trim());
            return ia == ib;
        } catch (NumberFormatException ex) {
            return eqIgnoreCase(a, b);
        }
    }
}
