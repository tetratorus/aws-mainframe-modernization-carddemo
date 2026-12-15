package com.carddemo.batch.io;

/**
 * Runtime exception thrown when a migrated COBOL batch I/O program encounters
 * a fatal file or data error (equivalent to COBOL {@code 9999-ABEND-PROGRAM} / {@code CEE3ABD}).
 */
public class BatchIoException extends RuntimeException {

    private final int abendCode;

    public BatchIoException(String message) {
        this(message, 999, null);
    }

    public BatchIoException(String message, Throwable cause) {
        this(message, 999, cause);
    }

    public BatchIoException(String message, int abendCode, Throwable cause) {
        super(message, cause);
        this.abendCode = abendCode;
    }

    public int getAbendCode() {
        return abendCode;
    }
}
