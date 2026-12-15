package com.carddemo.batch.posting;

import com.carddemo.shared.util.ZonedDecimalParser;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Parses fixed-width ASCII {@code DALYTRAN} sequential files ({@code CVTRA06Y.cpy}, 350 bytes/record)
 * into {@link DailyTransactionRecord} instances.
 */
public final class DailyTransactionFileParser {

    private DailyTransactionFileParser() {
    }

    public static List<DailyTransactionRecord> parseFile(Path file) throws IOException {
        List<String> lines = Files.readAllLines(file, StandardCharsets.ISO_8859_1);
        return parseLines(lines);
    }

    public static List<DailyTransactionRecord> parseLines(List<String> lines) {
        List<DailyTransactionRecord> records = new ArrayList<>();
        for (String line : lines) {
            if (line == null || line.length() < 304) {
                continue;
            }
            records.add(parseLine(line));
        }
        return records;
    }

    public static DailyTransactionRecord parseLine(String line) {
        if (line == null || line.length() < 304) {
            throw new IllegalArgumentException(
                    "DALYTRAN line shorter than minimum 304 characters: " + (line == null ? "null" : line.length()));
        }
        String tranId = slice(line, 0, 16);
        String tranTypeCd = slice(line, 16, 18);
        int tranCatCd = Integer.parseInt(slice(line, 18, 22));
        String tranSource = slice(line, 22, 32);
        String tranDesc = slice(line, 32, 132);
        BigDecimal tranAmt = ZonedDecimalParser.parse(slice(line, 132, 143), 2);
        String merchIdRaw = slice(line, 143, 152);
        Long merchantId = merchIdRaw.isEmpty() ? null : Long.parseLong(merchIdRaw);
        String merchantName = slice(line, 152, 202);
        String merchantCity = slice(line, 202, 252);
        String merchantZip = slice(line, 252, 262);
        String cardNum = slice(line, 262, 278);
        String origTs = slice(line, 278, 304);
        String procTs = slice(line, 304, 330);

        return new DailyTransactionRecord(
                tranId,
                tranTypeCd,
                tranCatCd,
                tranSource,
                tranDesc,
                tranAmt,
                merchantId,
                merchantName,
                merchantCity,
                merchantZip,
                cardNum,
                origTs,
                procTs,
                CobolFormatUtil.padRight(line, DailyTransactionRecord.RECORD_LENGTH)
        );
    }

    private static String slice(String s, int start, int end) {
        if (start >= s.length()) {
            return "";
        }
        return s.substring(start, Math.min(end, s.length())).trim();
    }
}
