package com.carddemo.batch.io;

import com.carddemo.shared.entity.CardXref;
import com.carddemo.shared.repository.CardXrefRepository;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

/**
 * Migrated COBOL batch program {@code CBACT03C.cbl} (JCL {@code READXREF.jcl}).
 * Reads {@code XREFFILE} sequentially by {@code XREF-CARD-NUM} and formats 50-byte {@code CVACT03Y} records.
 */
@Service
public class CardXrefBatchReaderService {

    public static final int XREF_RECLEN = 50;

    private final CardXrefRepository cardXrefRepository;

    public CardXrefBatchReaderService(CardXrefRepository cardXrefRepository) {
        this.cardXrefRepository = cardXrefRepository;
    }

    public record CardXrefReadResult(
            int recordsRead,
            List<CardXref> xrefs,
            List<String> formattedRecords,
            List<String> displayLines
    ) {
    }

    public CardXrefReadResult execute() {
        List<CardXref> xrefs = cardXrefRepository.findAll(Sort.by(Sort.Direction.ASC, "cardNum"));
        List<String> formattedRecords = new ArrayList<>(xrefs.size());
        List<String> displayLines = new ArrayList<>(xrefs.size() + 2);

        displayLines.add("START OF EXECUTION OF PROGRAM CBACT03C");
        for (CardXref xref : xrefs) {
            String rec = CobolFormatUtil.formatCardXrefRecord(xref);
            formattedRecords.add(rec);
            displayLines.add(rec);
        }
        displayLines.add("END OF EXECUTION OF PROGRAM CBACT03C");

        return new CardXrefReadResult(
                xrefs.size(),
                List.copyOf(xrefs),
                List.copyOf(formattedRecords),
                List.copyOf(displayLines)
        );
    }
}
