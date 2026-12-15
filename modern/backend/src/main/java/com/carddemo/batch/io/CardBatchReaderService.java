package com.carddemo.batch.io;

import com.carddemo.shared.entity.Card;
import com.carddemo.shared.repository.CardRepository;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

/**
 * Migrated COBOL batch program {@code CBACT02C.cbl} (JCL {@code READCARD.jcl}).
 * Reads {@code CARDFILE} sequentially by {@code CARD-NUM} and formats 150-byte {@code CVACT02Y} records.
 */
@Service
public class CardBatchReaderService {

    public static final int CARD_RECLEN = 150;

    private final CardRepository cardRepository;

    public CardBatchReaderService(CardRepository cardRepository) {
        this.cardRepository = cardRepository;
    }

    public record CardReadResult(
            int recordsRead,
            List<Card> cards,
            List<String> formattedRecords,
            List<String> displayLines
    ) {
    }

    public CardReadResult execute() {
        List<Card> cards = cardRepository.findAll(Sort.by(Sort.Direction.ASC, "cardNum"));
        List<String> formattedRecords = new ArrayList<>(cards.size());
        List<String> displayLines = new ArrayList<>(cards.size() + 2);

        displayLines.add("START OF EXECUTION OF PROGRAM CBACT02C");
        for (Card card : cards) {
            String rec = CobolFormatUtil.formatCardRecord(card);
            formattedRecords.add(rec);
            displayLines.add(rec);
        }
        displayLines.add("END OF EXECUTION OF PROGRAM CBACT02C");

        return new CardReadResult(
                cards.size(),
                List.copyOf(cards),
                List.copyOf(formattedRecords),
                List.copyOf(displayLines)
        );
    }
}
