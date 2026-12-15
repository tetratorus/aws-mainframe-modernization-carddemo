package com.carddemo.online.users.exception;

import com.carddemo.online.users.dto.UserErrorResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(basePackages = "com.carddemo.online.users")
public class UserAdminExceptionHandler {

    @ExceptionHandler(UserAdminException.class)
    public ResponseEntity<UserErrorResponse> handleUserAdminException(UserAdminException ex) {
        return ResponseEntity
                .status(ex.getStatus())
                .body(new UserErrorResponse(ex.getMessage(), ex.getField()));
    }
}
