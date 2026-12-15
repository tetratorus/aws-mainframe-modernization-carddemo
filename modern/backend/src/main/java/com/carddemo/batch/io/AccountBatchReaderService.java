package com.carddemo.batch.io;

import com.carddemo.shared.entity.Account;
import com.carddemo.shared.repository.AccountRepository;
import com.carddemo.shared.util.DateUtil;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

/**
 * Migrated COBOL batch program {@code CBACT01C.cbl} (JCL {@code READACCT.jcl}).
 * Reads {@code ACCTFILE} sequentially by {@code ACCT-ID} and produces:
 * <ul>
 *   <li>{@code OUTFILE} (107-byte fixed binary records with {@code COBDATFT} reissue date conversion
 *       and zero {@code CURR-CYC-DEBIT} defaulted to {@code 2525.00} in {@code COMP-3})</li>
 *   <li>{@code ARRYFILE} (110-byte fixed binary records with 5-element balance/debit array)</li>
 *   <li>{@code VBRCFILE} (variable-length 12-byte VB1 and 39-byte VB2 records)</li>
 * </ul>
 */
@Service
public class AccountBatchReaderService {

    public static final int OUTFILE_RECLEN = 107;
    public static final int ARRYFILE_RECLEN = 110;
    public static final int VB1_RECLEN = 12;
    public static final int VB2_RECLEN = 39;

    private static final BigDecimal DEFAULT_ZERO_DEBIT = new BigDecimal("2525.00");
    private static final BigDecimal ARR_DEBIT_1 = new BigDecimal("1005.00");
    private static final BigDecimal ARR_DEBIT_2 = new BigDecimal("1525.00");
    private static final BigDecimal ARR_BAL_3 = new BigDecimal("-1025.00");
    private static final BigDecimal ARR_DEBIT_3 = new BigDecimal("-2500.00");
    private static final BigDecimal ZERO_2 = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    private final AccountRepository accountRepository;

    public AccountBatchReaderService(AccountRepository accountRepository) {
        this.accountRepository = accountRepository;
    }

    public record OutAccountRecord(
            long acctId,
            String activeStatus,
            BigDecimal currBal,
            BigDecimal creditLimit,
            BigDecimal cashCreditLimit,
            String openDate,
            String expirationDate,
            String reissueDateCompact,
            BigDecimal currCycCredit,
            BigDecimal currCycDebit,
            String groupId,
            byte[] rawBytes
    ) {
    }

    public record ArrayBalanceEntry(BigDecimal currBal, BigDecimal currCycDebit) {
    }

    public record ArrayAccountRecord(
            long acctId,
            List<ArrayBalanceEntry> entries,
            byte[] rawBytes
    ) {
    }

    public record VbrcRecordPair(
            String vb1,
            String vb2
    ) {
    }

    public record AccountExtractResult(
            int recordsRead,
            List<Account> accounts,
            List<String> formattedAccountRecords,
            List<OutAccountRecord> outRecords,
            List<ArrayAccountRecord> arrayRecords,
            List<VbrcRecordPair> vbrcRecords,
            List<String> displayLines
    ) {
    }

    public AccountExtractResult execute() {
        return execute(null, null, null);
    }

    public AccountExtractResult execute(Path outFile, Path arrayFile, Path vbrcFile) {
        List<Account> accounts = accountRepository.findAll(Sort.by(Sort.Direction.ASC, "acctId"));
        List<String> formattedAccountRecords = new ArrayList<>(accounts.size());
        List<OutAccountRecord> outRecords = new ArrayList<>(accounts.size());
        List<ArrayAccountRecord> arrayRecords = new ArrayList<>(accounts.size());
        List<VbrcRecordPair> vbrcRecords = new ArrayList<>(accounts.size());
        List<String> displayLines = new ArrayList<>();

        displayLines.add("START OF EXECUTION OF PROGRAM CBACT01C");

        ByteArrayOutputStream outStream = new ByteArrayOutputStream(accounts.size() * OUTFILE_RECLEN);
        ByteArrayOutputStream arrStream = new ByteArrayOutputStream(accounts.size() * ARRYFILE_RECLEN);
        List<String> vbrcLines = new ArrayList<>(accounts.size() * 2);

        for (Account acct : accounts) {
            appendDisplayLines(displayLines, acct);
            String fullRecord = CobolFormatUtil.formatAccountRecord(acct);
            formattedAccountRecords.add(fullRecord);

            OutAccountRecord outRec = buildOutAccountRecord(acct);
            outRecords.add(outRec);
            outStream.writeBytes(outRec.rawBytes());

            ArrayAccountRecord arrRec = buildArrayAccountRecord(acct);
            arrayRecords.add(arrRec);
            arrStream.writeBytes(arrRec.rawBytes());

            VbrcRecordPair vbrc = buildVbrcRecordPair(acct);
            vbrcRecords.add(vbrc);
            displayLines.add("VBRC-REC1:" + vbrc.vb1());
            displayLines.add("VBRC-REC2:" + vbrc.vb2());
            vbrcLines.add(vbrc.vb1());
            vbrcLines.add(vbrc.vb2());

            displayLines.add(fullRecord);
        }

        displayLines.add("END OF EXECUTION OF PROGRAM CBACT01C");

        writeOutputs(outFile, outStream.toByteArray(), arrayFile, arrStream.toByteArray(), vbrcFile, vbrcLines);

        return new AccountExtractResult(
                accounts.size(),
                List.copyOf(accounts),
                List.copyOf(formattedAccountRecords),
                List.copyOf(outRecords),
                List.copyOf(arrayRecords),
                List.copyOf(vbrcRecords),
                List.copyOf(displayLines)
        );
    }

    private OutAccountRecord buildOutAccountRecord(Account acct) {
        BigDecimal currBal = scale2(acct.getCurrBal());
        BigDecimal creditLimit = scale2(acct.getCreditLimit());
        BigDecimal cashCreditLimit = scale2(acct.getCashCreditLimit());
        BigDecimal currCycCredit = scale2(acct.getCurrCycCredit());
        BigDecimal rawDebit = scale2(acct.getCurrCycDebit());
        BigDecimal outDebit = rawDebit.compareTo(BigDecimal.ZERO) == 0 ? DEFAULT_ZERO_DEBIT : rawDebit;

        DateUtil.DateConversionResult dateConv = DateUtil.convertDate("2", acct.getReissueDate(), "2");
        String reissueCompact = dateConv.valid() ? dateConv.outputDate() : "";

        byte[] raw = CobolFormatUtil.blankRecord(OUTFILE_RECLEN);
        CobolFormatUtil.writeAscii(raw, 0, CobolFormatUtil.formatUnsigned(acct.getAcctId(), 11), 11);
        CobolFormatUtil.writeAscii(raw, 11, acct.getActiveStatus(), 1);
        CobolFormatUtil.writeAscii(raw, 12, CobolFormatUtil.formatZonedSigned(currBal, 12, 2), 12);
        CobolFormatUtil.writeAscii(raw, 24, CobolFormatUtil.formatZonedSigned(creditLimit, 12, 2), 12);
        CobolFormatUtil.writeAscii(raw, 36, CobolFormatUtil.formatZonedSigned(cashCreditLimit, 12, 2), 12);
        CobolFormatUtil.writeAscii(raw, 48, acct.getOpenDate(), 10);
        CobolFormatUtil.writeAscii(raw, 58, acct.getExpirationDate(), 10);
        CobolFormatUtil.writeAscii(raw, 68, reissueCompact, 10);
        CobolFormatUtil.writeAscii(raw, 78, CobolFormatUtil.formatZonedSigned(currCycCredit, 12, 2), 12);
        CobolFormatUtil.writeBytes(raw, 90, CobolFormatUtil.encodeComp3(outDebit, 12, 2, true));
        CobolFormatUtil.writeAscii(raw, 97, acct.getGroupId(), 10);

        return new OutAccountRecord(
                acct.getAcctId(),
                acct.getActiveStatus(),
                currBal,
                creditLimit,
                cashCreditLimit,
                acct.getOpenDate(),
                acct.getExpirationDate(),
                reissueCompact,
                currCycCredit,
                outDebit,
                acct.getGroupId(),
                raw
        );
    }

    private ArrayAccountRecord buildArrayAccountRecord(Account acct) {
        BigDecimal currBal = scale2(acct.getCurrBal());
        List<ArrayBalanceEntry> entries = List.of(
                new ArrayBalanceEntry(currBal, ARR_DEBIT_1),
                new ArrayBalanceEntry(currBal, ARR_DEBIT_2),
                new ArrayBalanceEntry(ARR_BAL_3, ARR_DEBIT_3),
                new ArrayBalanceEntry(ZERO_2, ZERO_2),
                new ArrayBalanceEntry(ZERO_2, ZERO_2)
        );

        byte[] raw = CobolFormatUtil.blankRecord(ARRYFILE_RECLEN);
        CobolFormatUtil.writeAscii(raw, 0, CobolFormatUtil.formatUnsigned(acct.getAcctId(), 11), 11);
        int pos = 11;
        for (ArrayBalanceEntry entry : entries) {
            CobolFormatUtil.writeAscii(raw, pos, CobolFormatUtil.formatZonedSigned(entry.currBal(), 12, 2), 12);
            pos += 12;
            CobolFormatUtil.writeBytes(raw, pos, CobolFormatUtil.encodeComp3(entry.currCycDebit(), 12, 2, true));
            pos += 7;
        }
        // bytes 106..109 remain 4 spaces (ARR-FILLER PIC X(04))

        return new ArrayAccountRecord(acct.getAcctId(), entries, raw);
    }

    private VbrcRecordPair buildVbrcRecordPair(Account acct) {
        String acctIdStr = CobolFormatUtil.formatUnsigned(acct.getAcctId(), 11);
        String vb1 = acctIdStr + CobolFormatUtil.formatAlpha(acct.getActiveStatus(), 1);

        String reissueDate = acct.getReissueDate() == null ? "" : acct.getReissueDate();
        String reissueYyyy = CobolFormatUtil.formatAlpha(reissueDate, 4);
        String vb2 = acctIdStr
                + CobolFormatUtil.formatZonedSigned(scale2(acct.getCurrBal()), 12, 2)
                + CobolFormatUtil.formatZonedSigned(scale2(acct.getCreditLimit()), 12, 2)
                + reissueYyyy;

        return new VbrcRecordPair(vb1, vb2);
    }

    private void appendDisplayLines(List<String> lines, Account acct) {
        lines.add("ACCT-ID                 :" + CobolFormatUtil.formatUnsigned(acct.getAcctId(), 11));
        lines.add("ACCT-ACTIVE-STATUS      :" + CobolFormatUtil.formatAlpha(acct.getActiveStatus(), 1));
        lines.add("ACCT-CURR-BAL           :" + CobolFormatUtil.formatZonedSigned(acct.getCurrBal(), 12, 2));
        lines.add("ACCT-CREDIT-LIMIT       :" + CobolFormatUtil.formatZonedSigned(acct.getCreditLimit(), 12, 2));
        lines.add("ACCT-CASH-CREDIT-LIMIT  :" + CobolFormatUtil.formatZonedSigned(acct.getCashCreditLimit(), 12, 2));
        lines.add("ACCT-OPEN-DATE          :" + CobolFormatUtil.formatAlpha(acct.getOpenDate(), 10));
        lines.add("ACCT-EXPIRAION-DATE     :" + CobolFormatUtil.formatAlpha(acct.getExpirationDate(), 10));
        lines.add("ACCT-REISSUE-DATE       :" + CobolFormatUtil.formatAlpha(acct.getReissueDate(), 10));
        lines.add("ACCT-CURR-CYC-CREDIT    :" + CobolFormatUtil.formatZonedSigned(acct.getCurrCycCredit(), 12, 2));
        lines.add("ACCT-CURR-CYC-DEBIT     :" + CobolFormatUtil.formatZonedSigned(acct.getCurrCycDebit(), 12, 2));
        lines.add("ACCT-GROUP-ID           :" + CobolFormatUtil.formatAlpha(acct.getGroupId(), 10));
        lines.add("-------------------------------------------------");
    }

    private void writeOutputs(
            Path outFile,
            byte[] outBytes,
            Path arrayFile,
            byte[] arrBytes,
            Path vbrcFile,
            List<String> vbrcLines) {
        try {
            if (outFile != null) {
                if (outFile.getParent() != null) {
                    Files.createDirectories(outFile.getParent());
                }
                Files.write(outFile, outBytes);
            }
            if (arrayFile != null) {
                if (arrayFile.getParent() != null) {
                    Files.createDirectories(arrayFile.getParent());
                }
                Files.write(arrayFile, arrBytes);
            }
            if (vbrcFile != null) {
                if (vbrcFile.getParent() != null) {
                    Files.createDirectories(vbrcFile.getParent());
                }
                Files.write(vbrcFile, vbrcLines, StandardCharsets.ISO_8859_1);
            }
        } catch (IOException e) {
            throw new BatchIoException("CBACT01C: Error writing extract output files", e);
        }
    }

    private static BigDecimal scale2(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP);
    }
}
