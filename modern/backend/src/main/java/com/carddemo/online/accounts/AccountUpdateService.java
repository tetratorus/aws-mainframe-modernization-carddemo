package com.carddemo.online.accounts;

import com.carddemo.online.accounts.AccountDtos.AccountPayload;
import com.carddemo.online.accounts.AccountDtos.AccountUpdateRequest;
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

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Port of COBOL CICS program {@code COACTUPC.cbl} (Transaction CAUP - Account Update)
 * with complete field validation, no-change detection, optimistic concurrency check,
 * and transactional Account + Customer persistence.
 */
@Service
public class AccountUpdateService {

    private final CardXrefRepository cardXrefRepository;
    private final AccountRepository accountRepository;
    private final CustomerRepository customerRepository;

    public AccountUpdateService(
            CardXrefRepository cardXrefRepository,
            AccountRepository accountRepository,
            CustomerRepository customerRepository
    ) {
        this.cardXrefRepository = cardXrefRepository;
        this.accountRepository = accountRepository;
        this.customerRepository = customerRepository;
    }

    @Transactional(readOnly = true)
    public AccountViewResponse fetchAccountForUpdate(String acctIdRaw) {
        Optional<String> validationError = AccountCardValidators.validateAccountNumberForUpdate(acctIdRaw);
        if (validationError.isPresent()) {
            throw new AccountCardException(HttpStatus.BAD_REQUEST, validationError.get());
        }
        long acctId = Long.parseLong(acctIdRaw.trim());
        LoadedAccount loaded = loadAccountAndCustomer(acctId);
        return AccountViewResponse.of(
                loaded.account(),
                loaded.customer(),
                loaded.xref(),
                "CAUP",
                "COACTUPC",
                "Found account for update"
        );
    }

    @Transactional
    public AccountViewResponse updateAccount(String acctIdRaw, AccountUpdateRequest request) {
        Optional<String> acctErr = AccountCardValidators.validateAccountNumberForUpdate(acctIdRaw);
        if (acctErr.isPresent()) {
            throw new AccountCardException(HttpStatus.BAD_REQUEST, acctErr.get());
        }
        if (request == null || request.updated() == null) {
            throw new AccountCardException(HttpStatus.BAD_REQUEST, "Account update payload must be supplied.");
        }

        long acctId = Long.parseLong(acctIdRaw.trim());
        AccountPayload updated = request.updated();
        AccountPayload original = request.original();

        // 1. Field validation (COACTUPC 1200-EDIT-MAP-INPUTS)
        Map<String, String> fieldErrors = validatePayload(updated);
        if (!fieldErrors.isEmpty()) {
            String firstMessage = fieldErrors.values().iterator().next();
            throw new AccountCardException(HttpStatus.BAD_REQUEST, firstMessage, fieldErrors);
        }

        // 2. No-change detection (COACTUPC 1205-COMPARE-OLD-NEW)
        if (original != null && payloadsEquivalent(original, updated)) {
            throw new AccountCardException(
                    HttpStatus.BAD_REQUEST,
                    "No change detected with respect to values fetched."
            );
        }

        // 3. Re-read from DB and check optimistic concurrency (COACTUPC 9600-WRITE-PROCESSING / 9700-CHECK-CHANGE-IN-REC)
        LoadedAccount loaded = loadAccountAndCustomer(acctId);
        AccountPayload currentDb = AccountPayload.fromEntities(loaded.account(), loaded.customer());
        if (original != null && !payloadsEquivalent(original, currentDb)) {
            AccountViewResponse refreshed = AccountViewResponse.of(
                    loaded.account(),
                    loaded.customer(),
                    loaded.xref(),
                    "CAUP",
                    "COACTUPC",
                    "Record changed by some one else. Please review"
            );
            throw new AccountCardException(
                    HttpStatus.CONFLICT,
                    "Record changed by some one else. Please review",
                    Map.of(),
                    refreshed
            );
        }

        // 4. Apply changes transactionally to Account and Customer
        Account account = loaded.account();
        account.setActiveStatus(updated.activeStatus().trim().toUpperCase());
        account.setCurrBal(AccountCardValidators.parseSignedDecimal(updated.currBal()));
        account.setCreditLimit(AccountCardValidators.parseSignedDecimal(updated.creditLimit()));
        account.setCashCreditLimit(AccountCardValidators.parseSignedDecimal(updated.cashCreditLimit()));
        account.setOpenDate(updated.openDate().trim());
        account.setExpirationDate(updated.expirationDate().trim());
        account.setReissueDate(updated.reissueDate().trim());
        account.setCurrCycCredit(AccountCardValidators.parseSignedDecimal(updated.currCycCredit()));
        account.setCurrCycDebit(AccountCardValidators.parseSignedDecimal(updated.currCycDebit()));
        account.setAddrZip(updated.addrZip().trim());
        account.setGroupId(updated.groupId() == null ? "" : updated.groupId().trim());

        Customer customer = loaded.customer();
        customer.setFirstName(updated.firstName().trim());
        customer.setMiddleName(updated.middleName() == null ? "" : updated.middleName().trim());
        customer.setLastName(updated.lastName().trim());
        customer.setAddrLine1(updated.addrLine1().trim());
        customer.setAddrLine2(updated.addrLine2() == null ? "" : updated.addrLine2().trim());
        customer.setAddrLine3(updated.addrLine3().trim());
        customer.setAddrStateCd(updated.addrStateCd().trim().toUpperCase());
        customer.setAddrCountryCd(updated.addrCountryCd().trim().toUpperCase());
        customer.setAddrZip(updated.addrZip().trim());
        customer.setPhoneNum1(AccountCardValidators.normalizeUsPhone(updated.phoneNum1()));
        customer.setPhoneNum2(AccountCardValidators.normalizeUsPhone(updated.phoneNum2()));
        customer.setSsn(Long.parseLong(updated.ssn().trim().replace("-", "")));
        customer.setGovtIssuedId(updated.govtIssuedId() == null ? "" : updated.govtIssuedId().trim());
        customer.setDobYyyyMmDd(updated.dobYyyyMmDd().trim());
        customer.setEftAccountId(updated.eftAccountId().trim());
        customer.setPriCardHolderInd(updated.priCardHolderInd().trim().toUpperCase());
        customer.setFicoCreditScore(updated.ficoCreditScore());

        accountRepository.save(account);
        customerRepository.save(customer);

        return AccountViewResponse.of(
                account,
                customer,
                loaded.xref(),
                "CAUP",
                "COACTUPC",
                "Changes committed to database"
        );
    }

    private LoadedAccount loadAccountAndCustomer(long acctId) {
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

        return new LoadedAccount(xref, account, customer);
    }

    private Map<String, String> validatePayload(AccountPayload p) {
        Map<String, String> errors = new LinkedHashMap<>();

        check(errors, "activeStatus", AccountCardValidators.editYesNo("Account Active Status", p.activeStatus()));
        check(errors, "openDate", AccountCardValidators.editDate("Open Date", p.openDate(), false));
        check(errors, "creditLimit", AccountCardValidators.editSignedDecimal("Credit Limit", p.creditLimit()));
        check(errors, "expirationDate", AccountCardValidators.editDate("Expiry Date", p.expirationDate(), false));
        check(errors, "cashCreditLimit", AccountCardValidators.editSignedDecimal("Cash Credit Limit", p.cashCreditLimit()));
        check(errors, "reissueDate", AccountCardValidators.editDate("Reissue Date", p.reissueDate(), false));
        check(errors, "currBal", AccountCardValidators.editSignedDecimal("Current Balance", p.currBal()));
        check(errors, "currCycCredit", AccountCardValidators.editSignedDecimal("Current Cycle Credit", p.currCycCredit()));
        check(errors, "currCycDebit", AccountCardValidators.editSignedDecimal("Current Cycle Debit", p.currCycDebit()));
        check(errors, "groupId", AccountCardValidators.editAlphanumOpt("Account Group", p.groupId()));

        check(errors, "ssn", AccountCardValidators.editUsSsn(p.ssn()));
        check(errors, "dobYyyyMmDd", AccountCardValidators.editDate("Date of birth", p.dobYyyyMmDd(), true));
        check(errors, "ficoCreditScore", AccountCardValidators.editFicoScore("FICO Score", p.ficoCreditScore()));

        check(errors, "firstName", AccountCardValidators.editAlphaReqd("First Name", p.firstName()));
        check(errors, "middleName", AccountCardValidators.editAlphaOpt("Middle Name", p.middleName()));
        check(errors, "lastName", AccountCardValidators.editAlphaReqd("Last Name", p.lastName()));

        check(errors, "addrLine1", AccountCardValidators.editMandatory("Address Line 1", p.addrLine1()));
        check(errors, "addrLine3", AccountCardValidators.editAlphaReqd("City", p.addrLine3()));

        Optional<String> stateErr = AccountCardValidators.editUsStateCode("State", p.addrStateCd());
        check(errors, "addrStateCd", stateErr);

        check(errors, "addrCountryCd", AccountCardValidators.editAlphaReqd("Country", p.addrCountryCd()));

        Optional<String> zipErr = validateZip(p.addrZip());
        check(errors, "addrZip", zipErr);

        if (stateErr.isEmpty() && zipErr.isEmpty()) {
            check(errors, "addrZip", AccountCardValidators.editUsStateZipCombo(p.addrStateCd(), p.addrZip()));
        }

        check(errors, "phoneNum1", AccountCardValidators.editUsPhone("Phone 1", p.phoneNum1()));
        check(errors, "phoneNum2", AccountCardValidators.editUsPhone("Phone 2", p.phoneNum2()));

        check(errors, "govtIssuedId", AccountCardValidators.editAlphanumOpt("Govt Issued Id", p.govtIssuedId()));
        check(errors, "eftAccountId", AccountCardValidators.editNumReqd("EFT Account Id", p.eftAccountId(), 10));
        check(errors, "priCardHolderInd", AccountCardValidators.editYesNo("Primary Card Holder", p.priCardHolderInd()));

        return errors;
    }

    private Optional<String> validateZip(String zip) {
        if (zip == null || zip.isBlank()) {
            return Optional.of("Zip must be supplied.");
        }
        String trimmed = zip.trim();
        if (trimmed.length() < 5 || !trimmed.substring(0, 5).matches("\\d{5}")) {
            return Optional.of("Zip must be all numeric.");
        }
        if (Integer.parseInt(trimmed.substring(0, 5)) == 0) {
            return Optional.of("Zip must not be zero.");
        }
        return Optional.empty();
    }

    private void check(Map<String, String> errors, String field, Optional<String> error) {
        if (error.isPresent() && !errors.containsKey(field)) {
            errors.put(field, error.get());
        }
    }

    private boolean payloadsEquivalent(AccountPayload a, AccountPayload b) {
        return eqIgnoreCase(a.activeStatus(), b.activeStatus())
                && eqMoney(a.currBal(), b.currBal())
                && eqMoney(a.creditLimit(), b.creditLimit())
                && eqMoney(a.cashCreditLimit(), b.cashCreditLimit())
                && eqTrim(a.openDate(), b.openDate())
                && eqTrim(a.expirationDate(), b.expirationDate())
                && eqTrim(a.reissueDate(), b.reissueDate())
                && eqMoney(a.currCycCredit(), b.currCycCredit())
                && eqMoney(a.currCycDebit(), b.currCycDebit())
                && eqIgnoreCase(a.groupId(), b.groupId())
                && eqIgnoreCase(a.firstName(), b.firstName())
                && eqIgnoreCase(a.middleName(), b.middleName())
                && eqIgnoreCase(a.lastName(), b.lastName())
                && eqIgnoreCase(a.addrLine1(), b.addrLine1())
                && eqIgnoreCase(a.addrLine2(), b.addrLine2())
                && eqIgnoreCase(a.addrLine3(), b.addrLine3())
                && eqIgnoreCase(a.addrStateCd(), b.addrStateCd())
                && eqIgnoreCase(a.addrCountryCd(), b.addrCountryCd())
                && eqTrim(a.addrZip(), b.addrZip())
                && eqTrim(AccountCardValidators.normalizeUsPhone(a.phoneNum1()),
                          AccountCardValidators.normalizeUsPhone(b.phoneNum1()))
                && eqTrim(AccountCardValidators.normalizeUsPhone(a.phoneNum2()),
                          AccountCardValidators.normalizeUsPhone(b.phoneNum2()))
                && eqDigits(a.ssn(), b.ssn())
                && eqIgnoreCase(a.govtIssuedId(), b.govtIssuedId())
                && eqTrim(a.dobYyyyMmDd(), b.dobYyyyMmDd())
                && eqTrim(a.eftAccountId(), b.eftAccountId())
                && eqIgnoreCase(a.priCardHolderInd(), b.priCardHolderInd())
                && Objects.equals(a.ficoCreditScore(), b.ficoCreditScore());
    }

    private boolean eqTrim(String a, String b) {
        String sa = a == null ? "" : a.trim();
        String sb = b == null ? "" : b.trim();
        return sa.equals(sb);
    }

    private boolean eqIgnoreCase(String a, String b) {
        String sa = a == null ? "" : a.trim();
        String sb = b == null ? "" : b.trim();
        return sa.equalsIgnoreCase(sb);
    }

    private boolean eqDigits(String a, String b) {
        String sa = a == null ? "" : a.trim().replace("-", "");
        String sb = b == null ? "" : b.trim().replace("-", "");
        return sa.equals(sb);
    }

    private boolean eqMoney(String a, String b) {
        try {
            BigDecimal da = a == null || a.isBlank() ? BigDecimal.ZERO : AccountCardValidators.parseSignedDecimal(a);
            BigDecimal db = b == null || b.isBlank() ? BigDecimal.ZERO : AccountCardValidators.parseSignedDecimal(b);
            return da.compareTo(db) == 0;
        } catch (NumberFormatException ex) {
            return eqTrim(a, b);
        }
    }

    private record LoadedAccount(CardXref xref, Account account, Customer customer) {
    }
}
