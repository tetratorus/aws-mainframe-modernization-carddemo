package com.carddemo.online.accounts;

import com.carddemo.online.accounts.CardDtos.CardActionDispatchResponse;
import com.carddemo.online.accounts.CardDtos.CardActionSelectionRequest;
import com.carddemo.online.accounts.CardDtos.CardListResponse;
import com.carddemo.online.accounts.CardDtos.CardRow;
import com.carddemo.online.accounts.CardDtos.RowAction;
import com.carddemo.shared.entity.Card;
import com.carddemo.shared.repository.CardRepository;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Port of COBOL CICS program {@code COCRDLIC.cbl} (Transaction CCLI - Card List)
 * with exact 7-row pagination, keyset forward/backward navigation (PF7/PF8),
 * optional account/card filters, and row action validation (S -> COCRDSLC, U -> COCRDUPC).
 */
@Service
public class CardListService {

    public static final int PAGE_SIZE = 7;

    private final CardRepository cardRepository;

    public CardListService(CardRepository cardRepository) {
        this.cardRepository = cardRepository;
    }

    @Transactional(readOnly = true)
    public CardListResponse listCards(
            String acctIdFilter,
            String cardNumFilter,
            String direction,
            String cursorCardNum,
            Integer currentPageNum
    ) {
        Optional<String> acctErr = AccountCardValidators.validateOptionalAccountFilter(acctIdFilter);
        if (acctErr.isPresent()) {
            throw new AccountCardException(HttpStatus.BAD_REQUEST, acctErr.get());
        }
        Optional<String> cardErr = AccountCardValidators.validateOptionalCardFilter(cardNumFilter);
        if (cardErr.isPresent()) {
            throw new AccountCardException(HttpStatus.BAD_REQUEST, cardErr.get());
        }

        Long acctId = (acctIdFilter == null || acctIdFilter.isBlank()) ? null : Long.parseLong(acctIdFilter.trim());
        String cardNum = (cardNumFilter == null || cardNumFilter.isBlank()) ? null : cardNumFilter.trim();

        List<Card> allMatching = loadMatchingCardsSorted(acctId, cardNum);
        long totalMatching = allMatching.size();

        if (allMatching.isEmpty()) {
            return new CardListResponse(
                    List.of(),
                    1,
                    PAGE_SIZE,
                    0,
                    null,
                    null,
                    false,
                    false,
                    acctIdFilter == null ? "" : acctIdFilter.trim(),
                    cardNumFilter == null ? "" : cardNumFilter.trim(),
                    "CCLI",
                    "COCRDLIC",
                    "NO RECORDS FOUND FOR THIS SEARCH CONDITION."
            );
        }

        String dir = (direction == null || direction.isBlank()) ? "FIRST" : direction.trim().toUpperCase();
        int pageNum = (currentPageNum == null || currentPageNum < 1) ? 1 : currentPageNum;
        String message = "TYPE S FOR DETAIL, U TO UPDATE ANY RECORD";

        List<Card> pageCards;
        int resultingPageNum;

        if ("NEXT".equals(dir) && cursorCardNum != null && !cursorCardNum.isBlank()) {
            List<Card> after = allMatching.stream()
                    .filter(c -> c.getCardNum().compareTo(cursorCardNum.trim()) > 0)
                    .toList();
            if (after.isEmpty()) {
                // Stay on last page and report COBOL exact message
                int start = Math.max(0, allMatching.size() - PAGE_SIZE);
                pageCards = allMatching.subList(start, allMatching.size());
                resultingPageNum = pageNum;
                message = "NO MORE RECORDS TO SHOW";
            } else {
                pageCards = after.subList(0, Math.min(PAGE_SIZE, after.size()));
                resultingPageNum = pageNum + 1;
            }
        } else if ("PREV".equals(dir) && cursorCardNum != null && !cursorCardNum.isBlank()) {
            List<Card> before = allMatching.stream()
                    .filter(c -> c.getCardNum().compareTo(cursorCardNum.trim()) < 0)
                    .toList();
            if (before.isEmpty()) {
                pageCards = allMatching.subList(0, Math.min(PAGE_SIZE, allMatching.size()));
                resultingPageNum = 1;
                message = "NO PREVIOUS PAGES TO DISPLAY";
            } else {
                int start = Math.max(0, before.size() - PAGE_SIZE);
                pageCards = before.subList(start, before.size());
                resultingPageNum = Math.max(1, pageNum - 1);
            }
        } else {
            // FIRST page (or explicit page number)
            int start = Math.min((pageNum - 1) * PAGE_SIZE, Math.max(0, allMatching.size() - 1));
            if ("FIRST".equals(dir)) {
                start = 0;
                resultingPageNum = 1;
            } else {
                resultingPageNum = pageNum;
            }
            pageCards = allMatching.subList(start, Math.min(start + PAGE_SIZE, allMatching.size()));
        }

        String firstKey = pageCards.get(0).getCardNum();
        String lastKey = pageCards.get(pageCards.size() - 1).getCardNum();
        boolean hasPrev = allMatching.stream().anyMatch(c -> c.getCardNum().compareTo(firstKey) < 0);
        boolean hasNext = allMatching.stream().anyMatch(c -> c.getCardNum().compareTo(lastKey) > 0);

        List<CardRow> rows = pageCards.stream().map(CardRow::fromEntity).toList();

        return new CardListResponse(
                rows,
                resultingPageNum,
                PAGE_SIZE,
                totalMatching,
                firstKey,
                lastKey,
                hasNext,
                hasPrev,
                acctIdFilter == null ? "" : acctIdFilter.trim(),
                cardNumFilter == null ? "" : cardNumFilter.trim(),
                "CCLI",
                "COCRDLIC",
                message
        );
    }

    /**
     * Port of COCRDLIC 2250-EDIT-ARRAY: validates row action codes (S = Detail, U = Update)
     * and enforces single-row selection before XCTL dispatch.
     */
    public CardActionDispatchResponse validateAndDispatchAction(CardActionSelectionRequest request) {
        if (request == null || request.selections() == null) {
            throw new AccountCardException(HttpStatus.BAD_REQUEST, "INVALID ACTION CODE");
        }
        List<RowAction> active = new ArrayList<>();
        for (RowAction row : request.selections()) {
            if (row == null || row.actionCode() == null || row.actionCode().isBlank()) {
                continue;
            }
            String code = row.actionCode().trim().toUpperCase();
            if (!"S".equals(code) && !"U".equals(code)) {
                throw new AccountCardException(HttpStatus.BAD_REQUEST, "INVALID ACTION CODE");
            }
            active.add(new RowAction(row.cardNum(), row.acctId(), code));
        }
        if (active.isEmpty()) {
            throw new AccountCardException(HttpStatus.BAD_REQUEST, "TYPE S FOR DETAIL, U TO UPDATE ANY RECORD");
        }
        if (active.size() > 1) {
            throw new AccountCardException(
                    HttpStatus.BAD_REQUEST,
                    "PLEASE SELECT ONLY ONE RECORD TO VIEW OR UPDATE"
            );
        }

        RowAction selected = active.get(0);
        if ("S".equals(selected.actionCode())) {
            return new CardActionDispatchResponse(
                    "S",
                    "COCRDSLC",
                    "/cards/" + selected.cardNum() + "?acctId=" + selected.acctId(),
                    selected.cardNum(),
                    selected.acctId()
            );
        }
        return new CardActionDispatchResponse(
                "U",
                "COCRDUPC",
                "/cards/" + selected.cardNum() + "/edit?acctId=" + selected.acctId(),
                selected.cardNum(),
                selected.acctId()
        );
    }

    private List<Card> loadMatchingCardsSorted(Long acctId, String cardNum) {
        List<Card> candidates;
        if (cardNum != null) {
            candidates = cardRepository.findById(cardNum).map(List::of).orElse(List.of());
            if (acctId != null) {
                candidates = candidates.stream()
                        .filter(c -> acctId.equals(c.getAcctId()))
                        .toList();
            }
        } else if (acctId != null) {
            candidates = new ArrayList<>(cardRepository.findByAcctId(acctId));
            candidates.sort(Comparator.comparing(Card::getCardNum));
        } else {
            candidates = cardRepository.findAll(Sort.by(Sort.Direction.ASC, "cardNum"));
        }
        return candidates;
    }
}
