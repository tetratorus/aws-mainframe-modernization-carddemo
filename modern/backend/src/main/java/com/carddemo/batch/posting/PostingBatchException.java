package com.carddemo.batch.posting;

/**
 * Runtime exception corresponding to COBOL batch ABEND (CEE3ABD, ABCODE=999)
 * on unrecoverable I/O or reference-data lookup failures.
 */
public class PostingBatchException extends RuntimeException {

    private final int abendCode;
    private final String ioStatus;

    public PostingBatchException(String message) {
        this(message, 999, null, null);
    }

    public PostingBatchException(String message, String ioStatus) {
        this(message, 999, ioStatus, null);
    }

    public PostingBatchException(String message, Throwable cause) {
        this(message, 999, null, cause);
    }

    public PostingBatchException(String message, int abendCode, String ioStatus, Throwable cause) {
        super(message, cause);
        this.abendCode = abendCode;
        this.ioStatus = ioStatus;
    }

    public int getAbendCode() {
        return abendCode;
    }

    public String getIoStatus() {
        return ioStatus;
    }
}
