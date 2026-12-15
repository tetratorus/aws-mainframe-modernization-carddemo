package com.carddemo.online.transactions;

import com.carddemo.online.transactions.TransactionDtos.BillPaymentLookupResponse;
import com.carddemo.online.transactions.TransactionDtos.BillPaymentRequest;
import com.carddemo.online.transactions.TransactionDtos.BillPaymentResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/billing")
public class BillPaymentController {

    private final BillPaymentService service;

    public BillPaymentController(BillPaymentService service) {
        this.service = service;
    }

    @GetMapping("/{acctId}")
    public BillPaymentLookupResponse lookupAccount(@PathVariable String acctId) {
        return service.lookupAccount(acctId);
    }

    @PostMapping("/pay")
    public BillPaymentResponse processBillPayment(@RequestBody BillPaymentRequest request) {
        return service.processBillPayment(request);
    }
}
