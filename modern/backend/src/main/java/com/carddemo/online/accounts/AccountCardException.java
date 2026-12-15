package com.carddemo.online.accounts;

import org.springframework.http.HttpStatus;

import java.util.Collections;
import java.util.Map;

/**
 * Domain exception carrying exact COBOL screen error messages, HTTP status,
 * optional per-field validation errors, and optional refreshed record for 409 review.
 */
public class AccountCardException extends RuntimeException {

    private final HttpStatus status;
    private final Map<String, String> fieldErrors;
    private final Object latestData;

    public AccountCardException(HttpStatus status, String message) {
        this(status, message, Collections.emptyMap(), null);
    }

    public AccountCardException(HttpStatus status, String message, Map<String, String> fieldErrors) {
        this(status, message, fieldErrors, null);
    }

    public AccountCardException(HttpStatus status, String message, Map<String, String> fieldErrors, Object latestData) {
        super(message);
        this.status = status;
        this.fieldErrors = fieldErrors == null ? Collections.emptyMap() : fieldErrors;
        this.latestData = latestData;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public Map<String, String> getFieldErrors() {
        return fieldErrors;
    }

    public Object getLatestData() {
        return latestData;
    }
}
