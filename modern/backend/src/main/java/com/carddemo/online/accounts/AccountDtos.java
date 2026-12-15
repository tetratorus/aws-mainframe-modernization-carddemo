package com.carddemo.online.accounts;

import com.carddemo.shared.entity.Account;
import com.carddemo.shared.entity.CardXref;
import com.carddemo.shared.entity.Customer;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Request/response DTOs for COACTVWC (Account View) and COACTUPC (Account Update).
 */
public final class AccountDtos {

    private AccountDtos() {
    }

    public record AccountPayload(
            String activeStatus,
            String currBal,
            String creditLimit,
            String cashCreditLimit,
            String openDate,
            String expirationDate,
            String reissueDate,
            String currCycCredit,
            String currCycDebit,
            String groupId,
            String firstName,
            String middleName,
            String lastName,
            String addrLine1,
            String addrLine2,
            String addrLine3,
            String addrStateCd,
            String addrCountryCd,
            String addrZip,
            String phoneNum1,
            String phoneNum2,
            String ssn,
            String govtIssuedId,
            String dobYyyyMmDd,
            String eftAccountId,
            String priCardHolderInd,
            Integer ficoCreditScore
    ) {
        public static AccountPayload fromEntities(Account acct, Customer cust) {
            return new AccountPayload(
                    safe(acct.getActiveStatus()),
                    formatMoney(acct.getCurrBal()),
                    formatMoney(acct.getCreditLimit()),
                    formatMoney(acct.getCashCreditLimit()),
                    safe(acct.getOpenDate()),
                    safe(acct.getExpirationDate()),
                    safe(acct.getReissueDate()),
                    formatMoney(acct.getCurrCycCredit()),
                    formatMoney(acct.getCurrCycDebit()),
                    safe(acct.getGroupId()),
                    safe(cust.getFirstName()),
                    safe(cust.getMiddleName()),
                    safe(cust.getLastName()),
                    safe(cust.getAddrLine1()),
                    safe(cust.getAddrLine2()),
                    safe(cust.getAddrLine3()),
                    safe(cust.getAddrStateCd()),
                    safe(cust.getAddrCountryCd()),
                    safe(cust.getAddrZip()),
                    safe(cust.getPhoneNum1()),
                    safe(cust.getPhoneNum2()),
                    formatSsn(cust.getSsn()),
                    safe(cust.getGovtIssuedId()),
                    safe(cust.getDobYyyyMmDd()),
                    safe(cust.getEftAccountId()),
                    safe(cust.getPriCardHolderInd()),
                    cust.getFicoCreditScore()
            );
        }
    }

    public record AccountViewResponse(
            Long acctId,
            String acctIdFormatted,
            Long custId,
            String custIdFormatted,
            String cardNum,
            String transactionId,
            String programName,
            String message,
            AccountPayload data
    ) {
        public static AccountViewResponse of(
                Account acct,
                Customer cust,
                CardXref xref,
                String tranId,
                String programName,
                String message
        ) {
            return new AccountViewResponse(
                    acct.getAcctId(),
                    String.format("%011d", acct.getAcctId()),
                    cust.getCustId(),
                    String.format("%09d", cust.getCustId()),
                    xref.getCardNum(),
                    tranId,
                    programName,
                    message,
                    AccountPayload.fromEntities(acct, cust)
            );
        }
    }

    public record AccountUpdateRequest(
            AccountPayload original,
            AccountPayload updated
    ) {
    }

    public record ErrorResponse(
            int status,
            String message,
            Map<String, String> fieldErrors,
            Object latestData
    ) {
    }

    private static String safe(String val) {
        return val == null ? "" : val.trim();
    }

    private static String formatMoney(BigDecimal val) {
        return val == null ? "0.00" : val.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString();
    }

    private static String formatSsn(Long ssn) {
        if (ssn == null) {
            return "";
        }
        String digits = String.format("%09d", ssn);
        return digits.substring(0, 3) + "-" + digits.substring(3, 5) + "-" + digits.substring(5, 9);
    }
}
