package com.carddemo.online.accounts;

import com.carddemo.online.accounts.CardDtos.CardActionDispatchResponse;
import com.carddemo.online.accounts.CardDtos.CardActionSelectionRequest;
import com.carddemo.online.accounts.CardDtos.CardDetailResponse;
import com.carddemo.online.accounts.CardDtos.CardListResponse;
import com.carddemo.online.accounts.CardDtos.CardUpdateRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoints for Card List ({@code COCRDLIC} / CCLI),
 * Card Detail ({@code COCRDSLC} / CCDL), and Card Update ({@code COCRDUPC} / CCUP).
 */
@RestController
@RequestMapping("/api/cards")
public class CardController {

    private final CardListService cardListService;
    private final CardDetailService cardDetailService;
    private final CardUpdateService cardUpdateService;

    public CardController(
            CardListService cardListService,
            CardDetailService cardDetailService,
            CardUpdateService cardUpdateService
    ) {
        this.cardListService = cardListService;
        this.cardDetailService = cardDetailService;
        this.cardUpdateService = cardUpdateService;
    }

    @GetMapping
    public CardListResponse listCards(
            @RequestParam(name = "acctId", required = false) String acctId,
            @RequestParam(name = "cardNum", required = false) String cardNum,
            @RequestParam(name = "direction", required = false, defaultValue = "FIRST") String direction,
            @RequestParam(name = "cursor", required = false) String cursor,
            @RequestParam(name = "pageNum", required = false, defaultValue = "1") Integer pageNum
    ) {
        return cardListService.listCards(acctId, cardNum, direction, cursor, pageNum);
    }

    @PostMapping("/action")
    public CardActionDispatchResponse dispatchAction(@RequestBody CardActionSelectionRequest request) {
        return cardListService.validateAndDispatchAction(request);
    }

    @GetMapping("/detail")
    public CardDetailResponse getCardDetailByQuery(
            @RequestParam(name = "acctId", required = false) String acctId,
            @RequestParam(name = "cardNum", required = false) String cardNum
    ) {
        return cardDetailService.getCardDetail(cardNum, acctId, true);
    }

    @GetMapping("/{cardNum}")
    public CardDetailResponse getCardDetail(
            @PathVariable("cardNum") String cardNum,
            @RequestParam(name = "acctId", required = false) String acctId
    ) {
        return cardDetailService.getCardDetail(cardNum, acctId, false);
    }

    @PutMapping("/{cardNum}")
    public CardDetailResponse updateCard(
            @PathVariable("cardNum") String cardNum,
            @RequestBody CardUpdateRequest request
    ) {
        return cardUpdateService.updateCard(cardNum, request);
    }
}
