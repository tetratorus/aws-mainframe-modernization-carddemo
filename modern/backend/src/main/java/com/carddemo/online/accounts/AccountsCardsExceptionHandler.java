package com.carddemo.online.accounts;

import com.carddemo.online.accounts.AccountDtos.ErrorResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Package-scoped exception handler for {@code com.carddemo.online.accounts} controllers.
 */
@RestControllerAdvice(basePackageClasses = {AccountController.class, CardController.class})
public class AccountsCardsExceptionHandler {

    @ExceptionHandler(AccountCardException.class)
    public ResponseEntity<ErrorResponse> handleAccountCardException(AccountCardException ex) {
        ErrorResponse body = new ErrorResponse(
                ex.getStatus().value(),
                ex.getMessage(),
                ex.getFieldErrors(),
                ex.getLatestData()
        );
        return ResponseEntity.status(ex.getStatus()).body(body);
    }
}
