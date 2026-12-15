package com.carddemo.batch.interest;

/**
 * Mirrors COBOL CEE3ABD abend termination in batch programs CBACT04C and CBSTM03A.
 */
public class BatchAbendException extends RuntimeException {

    private final int abendCode;
    private final String fileStatus;

    public BatchAbendException(int abendCode, String fileStatus, String message) {
        super(message);
        this.abendCode = abendCode;
        this.fileStatus = fileStatus;
    }

    public int getAbendCode() {
        return abendCode;
    }

    public String getFileStatus() {
        return fileStatus;
    }
}
