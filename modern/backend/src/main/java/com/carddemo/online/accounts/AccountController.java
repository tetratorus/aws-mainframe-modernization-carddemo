package com.carddemo.online.accounts;

import com.carddemo.online.accounts.AccountDtos.AccountUpdateRequest;
import com.carddemo.online.accounts.AccountDtos.AccountViewResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoints for Account View ({@code COACTVWC} / CAVW) and Account Update ({@code COACTUPC} / CAUP).
 */
@RestController
@RequestMapping("/api/accounts")
public class AccountController {

    private final AccountViewService accountViewService;
    private final AccountUpdateService accountUpdateService;

    public AccountController(
            AccountViewService accountViewService,
            AccountUpdateService accountUpdateService
    ) {
        this.accountViewService = accountViewService;
        this.accountUpdateService = accountUpdateService;
    }

    @GetMapping("/{acctId}")
    public AccountViewResponse viewAccount(@PathVariable("acctId") String acctId) {
        return accountViewService.viewAccount(acctId);
    }

    @GetMapping("/{acctId}/edit")
    public AccountViewResponse fetchAccountForUpdate(@PathVariable("acctId") String acctId) {
        return accountUpdateService.fetchAccountForUpdate(acctId);
    }

    @PutMapping("/{acctId}")
    public AccountViewResponse updateAccount(
            @PathVariable("acctId") String acctId,
            @RequestBody AccountUpdateRequest request
    ) {
        return accountUpdateService.updateAccount(acctId, request);
    }
}
