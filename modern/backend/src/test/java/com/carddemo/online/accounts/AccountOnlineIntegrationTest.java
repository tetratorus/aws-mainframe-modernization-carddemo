package com.carddemo.online.accounts;

import com.carddemo.online.accounts.AccountDtos.AccountPayload;
import com.carddemo.online.accounts.AccountDtos.AccountUpdateRequest;
import com.carddemo.online.accounts.AccountDtos.AccountViewResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AccountOnlineIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void viewAccountReturnsSeededAccountAndCustomer() throws Exception {
        mockMvc.perform(get("/api/accounts/00000000001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.acctId", is(1)))
                .andExpect(jsonPath("$.acctIdFormatted", is("00000000001")))
                .andExpect(jsonPath("$.transactionId", is("CAVW")))
                .andExpect(jsonPath("$.programName", is("COACTVWC")))
                .andExpect(jsonPath("$.data.activeStatus", is("Y")))
                .andExpect(jsonPath("$.data.firstName", is("Immanuel")));
    }

    @Test
    void viewAccountValidatesInputAndHandlesMissingAccount() throws Exception {
        mockMvc.perform(get("/api/accounts/00000000000"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", is("Account number must be a non zero 11 digit number")));

        mockMvc.perform(get("/api/accounts/99999999999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message", is("Did not find this account in account card xref file")));
    }

    @Test
    void updateAccountSupportsValidationNoChangeOptimisticConflictAndCommit() throws Exception {
        // Fetch account 4 (has valid seed FICO 776, MI + 48xxx? Let's use valid fields on update)
        MvcResult fetchRes = mockMvc.perform(get("/api/accounts/00000000004/edit"))
                .andExpect(status().isOk())
                .andReturn();
        AccountViewResponse fetched = objectMapper.readValue(
                fetchRes.getResponse().getContentAsString(),
                AccountViewResponse.class
        );
        AccountPayload orig = fetched.data();

        // Prepare a fully COBOL-valid updated payload
        AccountPayload validUpdated = new AccountPayload(
                "Y",
                orig.currBal(),
                "45000.00",
                orig.cashCreditLimit(),
                orig.openDate(),
                orig.expirationDate(),
                orig.reissueDate(),
                orig.currCycCredit(),
                orig.currCycDebit(),
                orig.groupId(),
                "Delbert",
                "Kaia",
                "Parisian",
                "638 Blanda Gateway",
                "Apt 076",
                "Detroit",
                "MI",
                "USA",
                "48201",
                "(801)603-4121",
                "(212)555-6837",
                "660-35-4258",
                orig.govtIssuedId(),
                orig.dobYyyyMmDd(),
                orig.eftAccountId(),
                "Y",
                780
        );

        // 1. Validation error (FICO out of range)
        AccountPayload invalidFico = new AccountPayload(
                validUpdated.activeStatus(), validUpdated.currBal(), validUpdated.creditLimit(),
                validUpdated.cashCreditLimit(), validUpdated.openDate(), validUpdated.expirationDate(),
                validUpdated.reissueDate(), validUpdated.currCycCredit(), validUpdated.currCycDebit(),
                validUpdated.groupId(), validUpdated.firstName(), validUpdated.middleName(),
                validUpdated.lastName(), validUpdated.addrLine1(), validUpdated.addrLine2(),
                validUpdated.addrLine3(), validUpdated.addrStateCd(), validUpdated.addrCountryCd(),
                validUpdated.addrZip(), validUpdated.phoneNum1(), validUpdated.phoneNum2(),
                validUpdated.ssn(), validUpdated.govtIssuedId(), validUpdated.dobYyyyMmDd(),
                validUpdated.eftAccountId(), validUpdated.priCardHolderInd(), 200
        );
        mockMvc.perform(put("/api/accounts/00000000004")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AccountUpdateRequest(orig, invalidFico))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", is("FICO Score: should be between 300 and 850")));

        // 2. Successful commit
        MvcResult commitRes = mockMvc.perform(put("/api/accounts/00000000004")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AccountUpdateRequest(orig, validUpdated))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message", is("Changes committed to database")))
                .andExpect(jsonPath("$.data.creditLimit", is("45000.00")))
                .andExpect(jsonPath("$.data.ficoCreditScore", is(780)))
                .andReturn();

        AccountViewResponse afterCommit = objectMapper.readValue(
                commitRes.getResponse().getContentAsString(),
                AccountViewResponse.class
        );

        // 3. No-change detection against newly committed snapshot
        mockMvc.perform(put("/api/accounts/00000000004")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AccountUpdateRequest(afterCommit.data(), afterCommit.data()))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", is("No change detected with respect to values fetched.")));

        // 4. Optimistic concurrency conflict using stale original snapshot
        AccountPayload secondEdit = new AccountPayload(
                validUpdated.activeStatus(), validUpdated.currBal(), "50000.00",
                validUpdated.cashCreditLimit(), validUpdated.openDate(), validUpdated.expirationDate(),
                validUpdated.reissueDate(), validUpdated.currCycCredit(), validUpdated.currCycDebit(),
                validUpdated.groupId(), validUpdated.firstName(), validUpdated.middleName(),
                validUpdated.lastName(), validUpdated.addrLine1(), validUpdated.addrLine2(),
                validUpdated.addrLine3(), validUpdated.addrStateCd(), validUpdated.addrCountryCd(),
                validUpdated.addrZip(), validUpdated.phoneNum1(), validUpdated.phoneNum2(),
                validUpdated.ssn(), validUpdated.govtIssuedId(), validUpdated.dobYyyyMmDd(),
                validUpdated.eftAccountId(), validUpdated.priCardHolderInd(), 790
        );
        mockMvc.perform(put("/api/accounts/00000000004")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AccountUpdateRequest(orig, secondEdit))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", is("Record changed by some one else. Please review")))
                .andExpect(jsonPath("$.latestData.data.creditLimit", is("45000.00")))
                .andExpect(jsonPath("$.latestData", notNullValue()));
    }
}
