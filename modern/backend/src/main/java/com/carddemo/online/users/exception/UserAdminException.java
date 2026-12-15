package com.carddemo.online.users.exception;

import org.springframework.http.HttpStatus;

public class UserAdminException extends RuntimeException {

    private final HttpStatus status;
    private final String field;

    public UserAdminException(HttpStatus status, String message) {
        this(status, message, null);
    }

    public UserAdminException(HttpStatus status, String message, String field) {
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
