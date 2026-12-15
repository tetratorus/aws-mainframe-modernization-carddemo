package com.carddemo.online.accounts;

import com.carddemo.online.accounts.CardDtos.CardDetailResponse;
import com.carddemo.shared.entity.Card;
import com.carddemo.shared.repository.CardRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * Port of COBOL CICS program {@code COCRDSLC.cbl} (Transaction CCDL - Credit Card Detail).
 */
@Service
public class CardDetailService {

    private final CardRepository cardRepository;

    public CardDetailService(CardRepository cardRepository) {
        this.cardRepository = cardRepository;
    }

    @Transactional(readOnly = true)
    public CardDetailResponse getCardDetail(String cardNumRaw, String acctIdRaw, boolean requireAcctId) {
        if (requireAcctId || (acctIdRaw != null && !acctIdRaw.isBlank())) {
            Optional<String> acctErr = AccountCardValidators.validateAccountNumberForView(acctIdRaw);
            if (acctErr.isPresent()) {
                throw new AccountCardException(HttpStatus.BAD_REQUEST, acctErr.get());
            }
        }

        Optional<String> cardErr = AccountCardValidators.validateRequiredCardNumber(cardNumRaw);
        if (cardErr.isPresent()) {
            throw new AccountCardException(HttpStatus.BAD_REQUEST, cardErr.get());
        }

        String cardNum = cardNumRaw.trim();
        Card card = cardRepository.findById(cardNum)
                .orElseThrow(() -> new AccountCardException(
                        HttpStatus.NOT_FOUND,
                        "Did not find cards for this search condition"
                ));

        if (acctIdRaw != null && !acctIdRaw.isBlank()) {
            long expectedAcctId = Long.parseLong(acctIdRaw.trim());
            if (!Long.valueOf(expectedAcctId).equals(card.getAcctId())) {
                throw new AccountCardException(
                        HttpStatus.NOT_FOUND,
                        "Did not find cards for this search condition"
                );
            }
        }

        return CardDetailResponse.of(card, "CCDL", "COCRDSLC", "Displaying requested details");
    }
}
