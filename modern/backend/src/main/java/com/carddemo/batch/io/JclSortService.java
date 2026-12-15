package com.carddemo.batch.io;

import com.carddemo.shared.entity.Transaction;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * Replaces mainframe JCL {@code PGM=SORT} (DFSORT) steps such as {@code COMBTRAN.jcl STEP05R}
 * ({@code SORT FIELDS=(TRAN-ID,A)}).
 */
@Service
public class JclSortService {

    public enum SortType {
        /** Character comparison (DFSORT {@code CH}). */
        CH,
        /** Zoned decimal numeric comparison (DFSORT {@code ZD}). */
        ZD
    }

    public enum SortDirection {
        ASC,
        DESC
    }

    /**
     * DFSORT key specification using 1-based byte offset matching {@code SORT FIELDS=(pos,len,type,dir)}.
     */
    public record SortKey(int oneBasedStart, int length, SortType type, SortDirection direction) {
        public SortKey {
            if (oneBasedStart < 1) {
                throw new IllegalArgumentException("DFSORT start position must be >= 1, got " + oneBasedStart);
            }
            if (length < 1) {
                throw new IllegalArgumentException("DFSORT key length must be >= 1, got " + length);
            }
        }
    }

    /**
     * Sorts fixed-width records stably according to the supplied DFSORT key specifications.
     */
    public List<String> sortFixedWidthRecords(List<String> records, List<SortKey> keys) {
        if (records == null || records.isEmpty()) {
            return List.of();
        }
        List<String> sorted = new ArrayList<>(records);
        if (keys == null || keys.isEmpty()) {
            return List.copyOf(sorted);
        }

        Comparator<String> comparator = null;
        for (SortKey key : keys) {
            Comparator<String> keyComp = buildKeyComparator(key);
            comparator = (comparator == null) ? keyComp : comparator.thenComparing(keyComp);
        }
        sorted.sort(comparator);
        return List.copyOf(sorted);
    }

    /**
     * Implements {@code COMBTRAN.jcl STEP05R}: merges {@code TRANSACT.BKUP} and {@code SYSTRAN}
     * and sorts by {@code TRAN-ID} ascending ({@code SORT FIELDS=(1,16,CH,A)}).
     * When duplicate {@code tranId} values exist, later system transactions replace earlier backup rows.
     */
    public List<Transaction> combineAndSortTransactions(
            List<Transaction> backupTransactions,
            List<Transaction> systemTransactions) {
        Map<String, Transaction> merged = new LinkedHashMap<>();
        if (backupTransactions != null) {
            for (Transaction t : backupTransactions) {
                if (t != null && t.getTranId() != null) {
                    merged.put(t.getTranId(), t);
                }
            }
        }
        if (systemTransactions != null) {
            for (Transaction t : systemTransactions) {
                if (t != null && t.getTranId() != null) {
                    merged.put(t.getTranId(), t);
                }
            }
        }
        List<Transaction> result = new ArrayList<>(merged.values());
        result.sort(Comparator.comparing(Transaction::getTranId, Comparator.nullsFirst(Comparator.naturalOrder())));
        return List.copyOf(result);
    }

    private Comparator<String> buildKeyComparator(SortKey key) {
        int startIdx = key.oneBasedStart() - 1;
        int endIdx = startIdx + key.length();
        Comparator<String> base = (a, b) -> {
            String sliceA = safeSlice(a, startIdx, endIdx);
            String sliceB = safeSlice(b, startIdx, endIdx);
            if (key.type() == SortType.ZD) {
                BigDecimal numA = CobolFormatUtil.parseZonedSigned(sliceA, 0);
                BigDecimal numB = CobolFormatUtil.parseZonedSigned(sliceB, 0);
                return numA.compareTo(numB);
            }
            return sliceA.compareTo(sliceB);
        };
        return key.direction() == SortDirection.DESC ? base.reversed() : base;
    }

    private static String safeSlice(String s, int start, int end) {
        if (s == null || start >= s.length()) {
            return "";
        }
        return s.substring(start, Math.min(end, s.length()));
    }
}
