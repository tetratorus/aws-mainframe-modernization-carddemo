package com.carddemo.online.transactions;

import com.carddemo.online.transactions.TransactionDtos.TransactionAddRequest;
import com.carddemo.online.transactions.TransactionDtos.TransactionAddResponse;
import com.carddemo.online.transactions.TransactionDtos.TransactionDetailDto;
import com.carddemo.online.transactions.TransactionDtos.TransactionLastTemplateDto;
import com.carddemo.online.transactions.TransactionDtos.TransactionListResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/transactions")
public class TransactionController {

    private final TransactionOnlineService service;

    public TransactionController(TransactionOnlineService service) {
        this.service = service;
    }

    @GetMapping
    public TransactionListResponse listTransactions(
            @RequestParam(required = false) String tranId,
            @RequestParam(required = false, defaultValue = "INITIAL") String direction,
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false) Integer pageNum,
            @RequestParam(required = false) Boolean hasNextPage
    ) {
        return service.listTransactions(tranId, direction, cursor, pageNum, hasNextPage);
    }

    @GetMapping("/last")
    public TransactionLastTemplateDto getLastTransaction() {
        return service.getLastTransactionTemplate();
    }

    @GetMapping("/view")
    public TransactionDetailDto viewTransactionByParam(
            @RequestParam(required = false) String tranId
    ) {
        return service.getTransaction(tranId);
    }

    @GetMapping("/{tranId}")
    public TransactionDetailDto getTransaction(@PathVariable String tranId) {
        return service.getTransaction(tranId);
    }

    @PostMapping
    public ResponseEntity<TransactionAddResponse> addTransaction(@RequestBody TransactionAddRequest request) {
        TransactionAddResponse response = service.addTransaction(request);
        HttpStatus status = response.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(response);
    }
}
