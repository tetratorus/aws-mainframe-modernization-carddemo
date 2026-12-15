package com.carddemo.online.transactions;

import com.carddemo.online.transactions.TransactionDtos.ErrorResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(basePackages = "com.carddemo.online.transactions")
public class OnlineTransactionsExceptionHandler {

    @ExceptionHandler(OnlineTransactionsException.class)
    public ResponseEntity<ErrorResponse> handleOnlineTransactionsException(OnlineTransactionsException ex) {
        return ResponseEntity.status(ex.getStatus())
                .body(new ErrorResponse(ex.getMessage(), ex.getField()));
    }
}
