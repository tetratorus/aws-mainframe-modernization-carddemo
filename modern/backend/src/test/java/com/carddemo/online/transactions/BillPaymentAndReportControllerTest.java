package com.carddemo.online.transactions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.carddemo.shared.entity.Account;
import com.carddemo.shared.entity.Transaction;
import com.carddemo.shared.repository.AccountRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
class BillPaymentAndReportControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private AccountRepository accountRepository;
    @Autowired private OnlineTransactionRepository transactionRepository;

    @Test
    void billPaymentPaysBalanceInFullAndInsertsPaymentTransaction() throws Exception {
        // Use account 2 (currBal = 158.00) and restore afterward
        Account acctBefore = accountRepository.findById(2L).orElseThrow();
        BigDecimal originalBalance = acctBefore.getCurrBal();
        String createdTranId = null;

        try {
            // Empty account ID
            mockMvc.perform(post("/api/billing/pay")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"acctId\": \"\", \"confirm\": \"\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Acct ID can NOT be empty..."));

            // Lookup account 2
            mockMvc.perform(get("/api/billing/00000000002"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.payable").value(true))
                    .andExpect(jsonPath("$.currentBalance").value(158.00))
                    .andExpect(jsonPath("$.message").value("Confirm to make a bill payment..."));

            // Invalid confirm value
            mockMvc.perform(post("/api/billing/pay")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"acctId\": \"00000000002\", \"confirm\": \"X\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Invalid value. Valid values are (Y/N)..."));

            // Confirm = Y -> pays in full
            MvcResult payRes = mockMvc.perform(post("/api/billing/pay")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"acctId\": \"00000000002\", \"confirm\": \"Y\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.paid").value(true))
                    .andExpect(jsonPath("$.currentBalance").value(0.00))
                    .andExpect(jsonPath("$.message", containsString("Payment successful.  Your Transaction ID is ")))
                    .andReturn();

            createdTranId = objectMapper.readTree(payRes.getResponse().getContentAsString())
                    .get("tranId").asText();

            Transaction payTx = transactionRepository.findById(createdTranId).orElseThrow();
            assertThat(payTx.getTranTypeCd()).isEqualTo("02");
            assertThat(payTx.getTranCatCd()).isEqualTo(2);
            assertThat(payTx.getTranSource()).isEqualTo("POS TERM");
            assertThat(payTx.getTranDesc()).isEqualTo("BILL PAYMENT - ONLINE");
            assertThat(payTx.getTranAmt()).isEqualByComparingTo(originalBalance);
            assertThat(payTx.getMerchantId()).isEqualTo(999999999L);

            Account acctAfter = accountRepository.findById(2L).orElseThrow();
            assertThat(acctAfter.getCurrBal()).isEqualByComparingTo("0.00");

            // Paying again when balance is 0 -> "You have nothing to pay..."
            mockMvc.perform(post("/api/billing/pay")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"acctId\": \"00000000002\", \"confirm\": \"Y\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("You have nothing to pay..."));
        } finally {
            if (createdTranId != null) {
                transactionRepository.deleteById(createdTranId);
            }
            Account restore = accountRepository.findById(2L).orElseThrow();
            restore.setCurrBal(originalBalance);
            accountRepository.save(restore);
        }
    }

    @Test
    void transactionReportValidatesAndExecutesAsyncJob() throws Exception {
        // Missing report type
        mockMvc.perform(post("/api/reports/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reportType\": \"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Select a report type to print report..."));

        // Custom with invalid month
        mockMvc.perform(post("/api/reports/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "reportType": "CUSTOM",
                                  "startMonth": "13",
                                  "startDay": "01",
                                  "startYear": "2022",
                                  "endMonth": "12",
                                  "endDay": "31",
                                  "endYear": "2022",
                                  "confirm": "Y"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Start Date - Not a valid Month..."));

        // Custom without confirmation -> prompts
        mockMvc.perform(post("/api/reports/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "reportType": "CUSTOM",
                                  "startMonth": "01",
                                  "startDay": "01",
                                  "startYear": "2022",
                                  "endMonth": "12",
                                  "endDay": "31",
                                  "endYear": "2022",
                                  "confirm": ""
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.confirmationRequired").value(true))
                .andExpect(jsonPath("$.message").value("Please confirm to print the Custom report..."));

        // Invalid confirmation value -> exact COBOL quoted message
        mockMvc.perform(post("/api/reports/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "reportType": "MONTHLY",
                                  "confirm": "Z"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("\"Z\" is not a valid value to confirm..."));

        // Confirmed Custom report for 2022 -> triggers async job and finds seeded transactions
        MvcResult submitRes = mockMvc.perform(post("/api/reports/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "reportType": "CUSTOM",
                                  "startMonth": "01",
                                  "startDay": "01",
                                  "startYear": "2022",
                                  "endMonth": "12",
                                  "endDay": "31",
                                  "endYear": "2022",
                                  "confirm": "Y"
                                }
                                """))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.submitted").value(true))
                .andExpect(jsonPath("$.message").value("Custom report submitted for printing ..."))
                .andReturn();

        String jobId = objectMapper.readTree(submitRes.getResponse().getContentAsString())
                .get("jobId").asText();

        // Poll briefly for async job completion
        JsonNode jobNode = null;
        for (int i = 0; i < 30; i++) {
            MvcResult jobRes = mockMvc.perform(get("/api/reports/jobs/" + jobId))
                    .andExpect(status().isOk())
                    .andReturn();
            jobNode = objectMapper.readTree(jobRes.getResponse().getContentAsString());
            if ("COMPLETED".equals(jobNode.get("status").asText())) {
                break;
            }
            Thread.sleep(50);
        }

        assertThat(jobNode).isNotNull();
        assertThat(jobNode.get("status").asText()).isEqualTo("COMPLETED");
        assertThat(jobNode.get("startDate").asText()).isEqualTo("2022-01-01");
        assertThat(jobNode.get("endDate").asText()).isEqualTo("2022-12-31");
        assertThat(jobNode.get("transactionCount").asInt()).isGreaterThan(0);
    }
}
