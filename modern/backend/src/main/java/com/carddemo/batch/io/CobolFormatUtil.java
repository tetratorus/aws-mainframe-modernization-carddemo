package com.carddemo.batch.io;

import com.carddemo.shared.entity.Account;
import com.carddemo.shared.entity.Card;
import com.carddemo.shared.entity.CardXref;
import com.carddemo.shared.entity.Customer;
import com.carddemo.shared.entity.Transaction;
import com.carddemo.shared.util.ZonedDecimalParser;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * Exact COBOL fixed-width, zoned decimal, binary ({@code COMP}), and packed decimal ({@code COMP-3})
 * encoding/decoding utilities matching CardDemo copybooks ({@code CVACT01Y}, {@code CVACT02Y},
 * {@code CVACT03Y}, {@code CVCUS01Y}, {@code CVTRA05Y}, and {@code CVEXPORT}).
 */
public final class CobolFormatUtil {

    private CobolFormatUtil() {
    }

    public static String formatAlpha(String value, int length) {
        String s = value == null ? "" : value;
        if (s.length() >= length) {
            return s.substring(0, length);
        }
        StringBuilder sb = new StringBuilder(length);
        sb.append(s);
        while (sb.length() < length) {
            sb.append(' ');
        }
        return sb.toString();
    }

    public static String formatUnsigned(Number value, int digits) {
        long v = value == null ? 0L : Math.abs(value.longValue());
        String raw = Long.toString(v);
        if (raw.length() > digits) {
            return raw.substring(raw.length() - digits);
        }
        StringBuilder sb = new StringBuilder(digits);
        for (int i = raw.length(); i < digits; i++) {
            sb.append('0');
        }
        sb.append(raw);
        return sb.toString();
    }

    /**
     * Formats a {@link BigDecimal} as IBM ASCII signed zoned decimal with trailing overpunch,
     * round-tripping identically with {@link ZonedDecimalParser#parse(String, int)}.
     */
    public static String formatZonedSigned(BigDecimal value, int totalDigits, int scale) {
        BigDecimal scaled = (value == null ? BigDecimal.ZERO : value).setScale(scale, RoundingMode.HALF_UP);
        boolean negative = scaled.signum() < 0;
        BigInteger unscaled = scaled.abs().movePointRight(scale).toBigIntegerExact();
        String digits = unscaled.toString();
        if (digits.length() > totalDigits) {
            digits = digits.substring(digits.length() - totalDigits);
        }
        StringBuilder sb = new StringBuilder(totalDigits);
        for (int i = digits.length(); i < totalDigits; i++) {
            sb.append('0');
        }
        sb.append(digits);

        int lastIdx = sb.length() - 1;
        int lastDigit = sb.charAt(lastIdx) - '0';
        char overpunched;
        if (negative) {
            overpunched = (lastDigit == 0) ? '}' : (char) ('J' + (lastDigit - 1));
        } else {
            overpunched = (lastDigit == 0) ? '{' : (char) ('A' + (lastDigit - 1));
        }
        sb.setCharAt(lastIdx, overpunched);
        return sb.toString();
    }

    public static BigDecimal parseZonedSigned(String raw, int scale) {
        return ZonedDecimalParser.parse(raw, scale);
    }

    /**
     * Encodes a {@link BigDecimal} as IBM {@code COMP-3} packed decimal.
     * Byte length is {@code (totalDigits / 2) + 1}.
     */
    public static byte[] encodeComp3(BigDecimal value, int totalDigits, int scale, boolean signed) {
        int byteLen = (totalDigits / 2) + 1;
        int digitSlots = (byteLen * 2) - 1;
        BigDecimal scaled = (value == null ? BigDecimal.ZERO : value).setScale(scale, RoundingMode.HALF_UP);
        boolean negative = signed && scaled.signum() < 0;
        BigInteger unscaled = scaled.abs().movePointRight(scale).toBigIntegerExact();
        String digits = unscaled.toString();
        if (digits.length() > digitSlots) {
            digits = digits.substring(digits.length() - digitSlots);
        }
        StringBuilder padded = new StringBuilder(digitSlots);
        for (int i = digits.length(); i < digitSlots; i++) {
            padded.append('0');
        }
        padded.append(digits);

        byte[] out = new byte[byteLen];
        int nibbleIdx = 0;
        for (int i = 0; i < byteLen - 1; i++) {
            int hi = padded.charAt(nibbleIdx++) - '0';
            int lo = padded.charAt(nibbleIdx++) - '0';
            out[i] = (byte) ((hi << 4) | lo);
        }
        int lastDigit = padded.charAt(nibbleIdx) - '0';
        int signNibble = !signed ? 0x0F : (negative ? 0x0D : 0x0C);
        out[byteLen - 1] = (byte) ((lastDigit << 4) | signNibble);
        return out;
    }

    /**
     * Decodes an IBM {@code COMP-3} packed decimal slice into an exact {@link BigDecimal}.
     */
    public static BigDecimal decodeComp3(byte[] bytes, int offset, int length, int scale) {
        if (length <= 0 || offset < 0 || offset + length > bytes.length) {
            throw new IllegalArgumentException("Invalid COMP-3 slice: offset=" + offset + ", length=" + length);
        }
        StringBuilder digits = new StringBuilder(length * 2 - 1);
        for (int i = 0; i < length - 1; i++) {
            int b = bytes[offset + i] & 0xFF;
            int hi = (b >>> 4) & 0x0F;
            int lo = b & 0x0F;
            if (hi > 9 || lo > 9) {
                throw new IllegalArgumentException("Invalid COMP-3 BCD byte at index " + (offset + i));
            }
            digits.append((char) ('0' + hi));
            digits.append((char) ('0' + lo));
        }
        int lastByte = bytes[offset + length - 1] & 0xFF;
        int lastDigit = (lastByte >>> 4) & 0x0F;
        int signNibble = lastByte & 0x0F;
        if (lastDigit > 9) {
            throw new IllegalArgumentException("Invalid COMP-3 trailing digit nibble");
        }
        digits.append((char) ('0' + lastDigit));

        boolean negative;
        if (signNibble == 0x0D || signNibble == 0x0B) {
            negative = true;
        } else if (signNibble == 0x0C || signNibble == 0x0F || signNibble == 0x0A || signNibble == 0x0E) {
            negative = false;
        } else {
            throw new IllegalArgumentException("Invalid COMP-3 sign nibble: 0x" + Integer.toHexString(signNibble));
        }

        BigInteger unscaled = new BigInteger(digits.toString());
        if (negative) {
            unscaled = unscaled.negate();
        }
        return new BigDecimal(unscaled, scale);
    }

    /**
     * Encodes an integer value as big-endian IBM {@code COMP} binary (2, 4, or 8 bytes).
     */
    public static byte[] encodeComp(long value, int byteLength) {
        ByteBuffer buf = ByteBuffer.allocate(byteLength).order(ByteOrder.BIG_ENDIAN);
        switch (byteLength) {
            case 2 -> buf.putShort((short) value);
            case 4 -> buf.putInt((int) value);
            case 8 -> buf.putLong(value);
            default -> throw new IllegalArgumentException("Unsupported COMP byte length: " + byteLength);
        }
        return buf.array();
    }

    public static long decodeCompSigned(byte[] bytes, int offset, int byteLength) {
        ByteBuffer buf = ByteBuffer.wrap(bytes, offset, byteLength).order(ByteOrder.BIG_ENDIAN);
        return switch (byteLength) {
            case 2 -> buf.getShort();
            case 4 -> buf.getInt();
            case 8 -> buf.getLong();
            default -> throw new IllegalArgumentException("Unsupported COMP byte length: " + byteLength);
        };
    }

    public static long decodeCompUnsigned(byte[] bytes, int offset, int byteLength) {
        ByteBuffer buf = ByteBuffer.wrap(bytes, offset, byteLength).order(ByteOrder.BIG_ENDIAN);
        return switch (byteLength) {
            case 2 -> Short.toUnsignedLong(buf.getShort());
            case 4 -> Integer.toUnsignedLong(buf.getInt());
            case 8 -> buf.getLong();
            default -> throw new IllegalArgumentException("Unsupported COMP byte length: " + byteLength);
        };
    }

    public static byte[] asciiBytes(String s, int expectedLength) {
        String formatted = formatAlpha(s, expectedLength);
        return formatted.getBytes(StandardCharsets.ISO_8859_1);
    }

    public static String readAscii(byte[] bytes, int offset, int length) {
        return new String(bytes, offset, length, StandardCharsets.ISO_8859_1);
    }

    public static String readAsciiTrimmed(byte[] bytes, int offset, int length) {
        return readAscii(bytes, offset, length).trim();
    }

    public static void writeAscii(byte[] dest, int offset, String value, int length) {
        byte[] src = asciiBytes(value, length);
        System.arraycopy(src, 0, dest, offset, length);
    }

    public static void writeBytes(byte[] dest, int offset, byte[] src) {
        System.arraycopy(src, 0, dest, offset, src.length);
    }

    public static byte[] blankRecord(int length) {
        byte[] buf = new byte[length];
        Arrays.fill(buf, (byte) ' ');
        return buf;
    }

    /**
     * Formats an {@link Account} according to {@code CVACT01Y.cpy} (300 bytes).
     */
    public static String formatAccountRecord(Account a) {
        StringBuilder sb = new StringBuilder(300);
        sb.append(formatUnsigned(a.getAcctId(), 11));
        sb.append(formatAlpha(a.getActiveStatus(), 1));
        sb.append(formatZonedSigned(a.getCurrBal(), 12, 2));
        sb.append(formatZonedSigned(a.getCreditLimit(), 12, 2));
        sb.append(formatZonedSigned(a.getCashCreditLimit(), 12, 2));
        sb.append(formatAlpha(a.getOpenDate(), 10));
        sb.append(formatAlpha(a.getExpirationDate(), 10));
        sb.append(formatAlpha(a.getReissueDate(), 10));
        sb.append(formatZonedSigned(a.getCurrCycCredit(), 12, 2));
        sb.append(formatZonedSigned(a.getCurrCycDebit(), 12, 2));
        sb.append(formatAlpha(a.getAddrZip(), 10));
        sb.append(formatAlpha(a.getGroupId(), 10));
        sb.append(formatAlpha("", 178));
        return sb.toString();
    }

    /**
     * Formats a {@link Card} according to {@code CVACT02Y.cpy} (150 bytes).
     */
    public static String formatCardRecord(Card c) {
        StringBuilder sb = new StringBuilder(150);
        sb.append(formatAlpha(c.getCardNum(), 16));
        sb.append(formatUnsigned(c.getAcctId(), 11));
        sb.append(formatUnsigned(c.getCvvCd(), 3));
        sb.append(formatAlpha(c.getEmbossedName(), 50));
        sb.append(formatAlpha(c.getExpirationDate(), 10));
        sb.append(formatAlpha(c.getActiveStatus(), 1));
        sb.append(formatAlpha("", 59));
        return sb.toString();
    }

    /**
     * Formats a {@link CardXref} according to {@code CVACT03Y.cpy} (50 bytes).
     */
    public static String formatCardXrefRecord(CardXref x) {
        StringBuilder sb = new StringBuilder(50);
        sb.append(formatAlpha(x.getCardNum(), 16));
        sb.append(formatUnsigned(x.getCustId(), 9));
        sb.append(formatUnsigned(x.getAcctId(), 11));
        sb.append(formatAlpha("", 14));
        return sb.toString();
    }

    /**
     * Formats a {@link Customer} according to {@code CVCUS01Y.cpy} (500 bytes).
     */
    public static String formatCustomerRecord(Customer c) {
        StringBuilder sb = new StringBuilder(500);
        sb.append(formatUnsigned(c.getCustId(), 9));
        sb.append(formatAlpha(c.getFirstName(), 25));
        sb.append(formatAlpha(c.getMiddleName(), 25));
        sb.append(formatAlpha(c.getLastName(), 25));
        sb.append(formatAlpha(c.getAddrLine1(), 50));
        sb.append(formatAlpha(c.getAddrLine2(), 50));
        sb.append(formatAlpha(c.getAddrLine3(), 50));
        sb.append(formatAlpha(c.getAddrStateCd(), 2));
        sb.append(formatAlpha(c.getAddrCountryCd(), 3));
        sb.append(formatAlpha(c.getAddrZip(), 10));
        sb.append(formatAlpha(c.getPhoneNum1(), 15));
        sb.append(formatAlpha(c.getPhoneNum2(), 15));
        sb.append(formatUnsigned(c.getSsn(), 9));
        sb.append(formatAlpha(c.getGovtIssuedId(), 20));
        sb.append(formatAlpha(c.getDobYyyyMmDd(), 10));
        sb.append(formatAlpha(c.getEftAccountId(), 10));
        sb.append(formatAlpha(c.getPriCardHolderInd(), 1));
        sb.append(formatUnsigned(c.getFicoCreditScore(), 3));
        sb.append(formatAlpha("", 168));
        return sb.toString();
    }

    /**
     * Formats a {@link Transaction} according to {@code CVTRA05Y.cpy} (350 bytes).
     */
    public static String formatTransactionRecord(Transaction t) {
        StringBuilder sb = new StringBuilder(350);
        sb.append(formatAlpha(t.getTranId(), 16));
        sb.append(formatAlpha(t.getTranTypeCd(), 2));
        sb.append(formatUnsigned(t.getTranCatCd(), 4));
        sb.append(formatAlpha(t.getTranSource(), 10));
        sb.append(formatAlpha(t.getTranDesc(), 100));
        sb.append(formatZonedSigned(t.getTranAmt(), 11, 2));
        sb.append(formatUnsigned(t.getMerchantId(), 9));
        sb.append(formatAlpha(t.getMerchantName(), 50));
        sb.append(formatAlpha(t.getMerchantCity(), 50));
        sb.append(formatAlpha(t.getMerchantZip(), 10));
        sb.append(formatAlpha(t.getCardNum(), 16));
        sb.append(formatAlpha(t.getOrigTs(), 26));
        sb.append(formatAlpha(t.getProcTs(), 26));
        sb.append(formatAlpha("", 20));
        return sb.toString();
    }
}
