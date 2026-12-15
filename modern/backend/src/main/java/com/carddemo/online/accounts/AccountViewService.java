package com.carddemo.online.accounts;

import com.carddemo.online.accounts.AccountDtos.AccountViewResponse;
import com.carddemo.shared.entity.Account;
import com.carddemo.shared.entity.CardXref;
import com.carddemo.shared.entity.Customer;
import com.carddemo.shared.repository.AccountRepository;
import com.carddemo.shared.repository.CardXrefRepository;
import com.carddemo.shared.repository.CustomerRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * Port of COBOL CICS program {@code COACTVWC.cbl} (Transaction CAVW - Account View).
 */
@Service
public class AccountViewService {

    private final CardXrefRepository cardXrefRepository;
    private final AccountRepository accountRepository;
    private final CustomerRepository customerRepository;

    public AccountViewService(
            CardXrefRepository cardXrefRepository,
            AccountRepository accountRepository,
            CustomerRepository customerRepository
    ) {
        this.cardXrefRepository = cardXrefRepository;
        this.accountRepository = accountRepository;
        this.customerRepository = customerRepository;
    }

    @Transactional(readOnly = true)
    public AccountViewResponse viewAccount(String acctIdRaw) {
        Optional<String> validationError = AccountCardValidators.validateAccountNumberForView(acctIdRaw);
        if (validationError.isPresent()) {
            throw new AccountCardException(HttpStatus.BAD_REQUEST, validationError.get());
        }

        long acctId = Long.parseLong(acctIdRaw.trim());

        List<CardXref> xrefs = cardXrefRepository.findByAcctId(acctId);
        if (xrefs.isEmpty()) {
            throw new AccountCardException(
                    HttpStatus.NOT_FOUND,
                    "Did not find this account in account card xref file"
            );
        }
        CardXref xref = xrefs.get(0);

        Account account = accountRepository.findById(acctId)
                .orElseThrow(() -> new AccountCardException(
                        HttpStatus.NOT_FOUND,
                        "Did not find this account in account master file"
                ));

        Customer customer = customerRepository.findById(xref.getCustId())
                .orElseThrow(() -> new AccountCardException(
                        HttpStatus.NOT_FOUND,
                        "Did not find associated customer in master file"
                ));

        return AccountViewResponse.of(
                account,
                customer,
                xref,
                "CAVW",
                "COACTVWC",
                "Displaying details of given Account"
        );
    }
}
