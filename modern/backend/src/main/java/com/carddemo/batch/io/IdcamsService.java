package com.carddemo.batch.io;

import com.carddemo.shared.entity.Transaction;
import com.carddemo.shared.repository.TransactionRepository;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.NavigableMap;
import java.util.TreeMap;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Replaces mainframe JCL {@code PGM=IDCAMS} utility steps used across {@code TRANBKP.jcl},
 * {@code COMBTRAN.jcl}, and {@code TRANIDX.jcl}:
 * <ul>
 *   <li>{@code REPRO} backup of {@code TRANSACT.VSAM.KSDS} to a 350-byte sequential file</li>
 *   <li>{@code REPRO} reload of combined transactions into {@code transactions}</li>
 *   <li>{@code DEFINE ALTERNATEINDEX} / {@code BLDINDEX} on {@code TRAN-PROC-TS} (offset 304, length 26)</li>
 * </ul>
 */
@Service
public class IdcamsService {

    private final TransactionRepository transactionRepository;

    public IdcamsService(TransactionRepository transactionRepository) {
        this.transactionRepository = transactionRepository;
    }

    public record BackupResult(
            int recordCount,
            List<Transaction> transactions,
            List<String> formattedRecords
    ) {
    }

    /**
     * Implements {@code TRANBKP.jcl STEP05R} ({@code REPRO} from KSDS to sequential backup dataset).
     */
    public BackupResult reproTransactionsToBackup(Path backupFile) {
        List<Transaction> transactions = transactionRepository.findAll(Sort.by(Sort.Direction.ASC, "tranId"));
        List<String> formatted = new ArrayList<>(transactions.size());
        for (Transaction t : transactions) {
            formatted.add(CobolFormatUtil.formatTransactionRecord(t));
        }

        if (backupFile != null) {
            try {
                if (backupFile.getParent() != null) {
                    Files.createDirectories(backupFile.getParent());
                }
                Files.write(backupFile, formatted, StandardCharsets.ISO_8859_1);
            } catch (IOException e) {
                throw new BatchIoException("IDCAMS REPRO: Error writing transaction backup " + backupFile, e);
            }
        }

        return new BackupResult(transactions.size(), List.copyOf(transactions), List.copyOf(formatted));
    }

    /**
     * Implements {@code COMBTRAN.jcl STEP10} ({@code REPRO INFILE(TRANSACT) OUTFILE(TRANVSAM)}).
     * When {@code replaceExisting} is true, deletes existing rows before loading (matching
     * {@code TRANBKP.jcl} DELETE/DEFINE CLUSTER followed by {@code COMBTRAN.jcl} REPRO).
     */
    @Transactional
    public int reproTransactionsToMaster(List<Transaction> transactions, boolean replaceExisting) {
        if (replaceExisting) {
            transactionRepository.deleteAllInBatch();
        }
        if (transactions == null || transactions.isEmpty()) {
            return 0;
        }
        List<Transaction> saved = transactionRepository.saveAll(transactions);
        return saved.size();
    }

    /**
     * Implements {@code TRANIDX.jcl STEP20/STEP25/STEP30} ({@code DEFINE ALTERNATEINDEX} +
     * {@code BLDINDEX} on {@code TRAN-PROC-TS}, non-unique key, ascending order).
     */
    public NavigableMap<String, List<Transaction>> buildTransactionProcTsAlternateIndex() {
        List<Transaction> all = transactionRepository.findAll(Sort.by(Sort.Direction.ASC, "tranId"));
        NavigableMap<String, List<Transaction>> aix = new TreeMap<>();
        for (Transaction t : all) {
            String key = t.getProcTs() == null ? "" : t.getProcTs();
            aix.computeIfAbsent(key, k -> new ArrayList<>()).add(t);
        }
        for (List<Transaction> bucket : aix.values()) {
            bucket.sort(Comparator.comparing(Transaction::getTranId));
        }
        return aix;
    }
}
