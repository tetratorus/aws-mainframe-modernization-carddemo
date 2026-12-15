package com.carddemo.online.accounts;

import com.carddemo.shared.entity.Card;

import java.util.List;

/**
 * Request/response DTOs for COCRDLIC (Card List), COCRDSLC (Card Detail), and COCRDUPC (Card Update).
 */
public final class CardDtos {

    private CardDtos() {
    }

    public record CardRow(
            String cardNum,
            Long acctId,
            String acctIdFormatted,
            String activeStatus,
            String embossedName,
            String expirationDate
    ) {
        public static CardRow fromEntity(Card card) {
            return new CardRow(
                    card.getCardNum(),
                    card.getAcctId(),
                    String.format("%011d", card.getAcctId()),
                    card.getActiveStatus() == null ? "" : card.getActiveStatus().trim(),
                    card.getEmbossedName() == null ? "" : card.getEmbossedName().trim(),
                    card.getExpirationDate() == null ? "" : card.getExpirationDate().trim()
            );
        }
    }

    public record CardListResponse(
            List<CardRow> items,
            int pageNum,
            int pageSize,
            long totalMatching,
            String firstCardNum,
            String lastCardNum,
            boolean hasNextPage,
            boolean hasPrevPage,
            String acctIdFilter,
            String cardNumFilter,
            String transactionId,
            String programName,
            String message
    ) {
    }

    public record CardEditablePayload(
            String embossedName,
            String activeStatus,
            String expiryMonth,
            String expiryYear
    ) {
        public static CardEditablePayload fromEntity(Card card) {
            String exp = card.getExpirationDate() == null ? "" : card.getExpirationDate().trim();
            String year = exp.length() >= 4 ? exp.substring(0, 4) : "";
            String month = exp.length() >= 7 ? exp.substring(5, 7) : "";
            return new CardEditablePayload(
                    card.getEmbossedName() == null ? "" : card.getEmbossedName().trim(),
                    card.getActiveStatus() == null ? "" : card.getActiveStatus().trim(),
                    month,
                    year
            );
        }
    }

    public record CardDetailResponse(
            String cardNum,
            Long acctId,
            String acctIdFormatted,
            Integer cvvCd,
            String embossedName,
            String expirationDate,
            String expiryYear,
            String expiryMonth,
            String expiryDay,
            String activeStatus,
            String transactionId,
            String programName,
            String message,
            CardEditablePayload editable
    ) {
        public static CardDetailResponse of(Card card, String tranId, String programName, String message) {
            String exp = card.getExpirationDate() == null ? "" : card.getExpirationDate().trim();
            String year = exp.length() >= 4 ? exp.substring(0, 4) : "";
            String month = exp.length() >= 7 ? exp.substring(5, 7) : "";
            String day = exp.length() >= 10 ? exp.substring(8, 10) : "01";
            return new CardDetailResponse(
                    card.getCardNum(),
                    card.getAcctId(),
                    String.format("%011d", card.getAcctId()),
                    card.getCvvCd(),
                    card.getEmbossedName() == null ? "" : card.getEmbossedName().trim(),
                    exp,
                    year,
                    month,
                    day,
                    card.getActiveStatus() == null ? "" : card.getActiveStatus().trim(),
                    tranId,
                    programName,
                    message,
                    CardEditablePayload.fromEntity(card)
            );
        }
    }

    public record CardUpdateRequest(
            String acctId,
            CardEditablePayload original,
            CardEditablePayload updated
    ) {
    }

    public record CardActionSelectionRequest(
            List<RowAction> selections
    ) {
    }

    public record RowAction(
            String cardNum,
            Long acctId,
            String actionCode
    ) {
    }

    public record CardActionDispatchResponse(
            String actionCode,
            String targetProgram,
            String targetRoute,
            String cardNum,
            Long acctId
    ) {
    }
}
