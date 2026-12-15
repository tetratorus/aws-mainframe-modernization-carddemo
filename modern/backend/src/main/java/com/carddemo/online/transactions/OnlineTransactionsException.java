package com.carddemo.online.transactions;

import org.springframework.http.HttpStatus;

public class OnlineTransactionsException extends RuntimeException {

    private final HttpStatus status;
    private final String field;

    public OnlineTransactionsException(HttpStatus status, String message) {
        this(status, message, null);
    }

    public OnlineTransactionsException(HttpStatus status, String message, String field) {
        super(message);
        this.status = status;
        this.field = field;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getField() {
        return field;
    }
}
