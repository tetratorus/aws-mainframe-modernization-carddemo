package com.carddemo.e2e;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.carddemo.shared.entity.Account;
import com.carddemo.shared.repository.AccountRepository;
import com.carddemo.shared.repository.TransactionRepository;
import com.carddemo.shared.repository.UserRepository;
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

/**
 * End-to-end API journey test covering sign-on, main/admin menus, accounts, cards,
 * transactions, bill payment, async CORPT00C -> CBTRN03C report submission, and admin user CRUD.
 */
@SpringBootTest
@AutoConfigureMockMvc
class CardDemoOnlineE2eIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private AccountRepository accountRepository;
    @Autowired private TransactionRepository transactionRepository;
    @Autowired private UserRepository userRepository;

    @Test
    void fullOnlineUserAndAdminJourneysSucceedEndToEnd() throws Exception {
        // 1. Sign on as regular user (COSGN00C) and verify main menu (COMEN01C)
        MvcResult userLogin = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"USER0001\",\"password\":\"PASSWORD\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.userId").value("USER0001"))
                .andExpect(jsonPath("$.user.userType").value("U"))
                .andExpect(jsonPath("$.targetRoute").value("/menu"))
                .andReturn();
        String userToken = objectMapper.readTree(userLogin.getResponse().getContentAsString())
                .get("token").asText();

        mockMvc.perform(get("/api/menus").param("type", "main")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.options.length()").value(11));

        // Regular user cannot access Admin Menu or /api/users
        mockMvc.perform(get("/api/menus").param("type", "admin")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/users")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isForbidden());

        // 2. Accounts & Cards (COACTVWC, COCRDLIC, COCRDSLC)
        mockMvc.perform(get("/api/accounts/00000000001")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.acctIdFormatted").value("00000000001"));

        MvcResult cardsRes = mockMvc.perform(get("/api/cards")
                        .param("acctId", "00000000001")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andReturn();
        String cardNum = objectMapper.readTree(cardsRes.getResponse().getContentAsString())
                .get("items").get(0).get("cardNum").asText();

        mockMvc.perform(get("/api/cards/" + cardNum)
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cardNum").value(cardNum));

        // 3. Transactions (COTRN00C, COTRN01C)
        MvcResult txListRes = mockMvc.perform(get("/api/transactions")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(10))
                .andReturn();
        String firstTranId = objectMapper.readTree(txListRes.getResponse().getContentAsString())
                .get("items").get(0).get("tranId").asText();

        mockMvc.perform(get("/api/transactions/" + firstTranId)
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tranId").value(firstTranId));

        // 4. Bill Payment (COBIL00C) on account 3, restoring state afterward
        Account acct3 = accountRepository.findById(3L).orElseThrow();
        BigDecimal origBal3 = acct3.getCurrBal();
        String billPayTranId = null;
        try {
            MvcResult payRes = mockMvc.perform(post("/api/billing/pay")
                            .header("Authorization", "Bearer " + userToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"acctId\":\"00000000003\",\"confirm\":\"Y\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.paid").value(true))
                    .andExpect(jsonPath("$.currentBalance").value(0.00))
                    .andReturn();
            billPayTranId = objectMapper.readTree(payRes.getResponse().getContentAsString())
                    .get("tranId").asText();
        } finally {
            if (billPayTranId != null) {
                transactionRepository.deleteById(billPayTranId);
            }
            Account restore = accountRepository.findById(3L).orElseThrow();
            restore.setCurrBal(origBal3);
            accountRepository.save(restore);
        }

        // 5. Async Report Submission (CORPT00C -> CBTRN03C)
        MvcResult rptRes = mockMvc.perform(post("/api/reports/transactions")
                        .header("Authorization", "Bearer " + userToken)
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
                .andReturn();
        String jobId = objectMapper.readTree(rptRes.getResponse().getContentAsString())
                .get("jobId").asText();

        JsonNode jobNode = null;
        for (int i = 0; i < 40; i++) {
            MvcResult poll = mockMvc.perform(get("/api/reports/jobs/" + jobId)
                            .header("Authorization", "Bearer " + userToken))
                    .andExpect(status().isOk())
                    .andReturn();
            jobNode = objectMapper.readTree(poll.getResponse().getContentAsString());
            if ("COMPLETED".equals(jobNode.get("status").asText())) {
                break;
            }
            Thread.sleep(50);
        }
        assertThat(jobNode).isNotNull();
        assertThat(jobNode.get("status").asText()).isEqualTo("COMPLETED");
        assertThat(jobNode.get("transactionCount").asInt()).isEqualTo(300);
        assertThat(jobNode.get("reportLines").isArray()).isTrue();
        assertThat(jobNode.get("reportLines").size()).isGreaterThan(10);
        assertThat(jobNode.get("reportLines").get(0).asText()).startsWith("DALYREPT").hasSize(133);

        // 6. Admin Sign-on (COSGN00C -> COADM01C) and User CRUD (COUSR00C-COUSR03C) using Bearer token
        MvcResult adminLogin = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"ADMIN001\",\"password\":\"PASSWORD\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.userType").value("A"))
                .andExpect(jsonPath("$.targetRoute").value("/admin-menu"))
                .andReturn();
        String adminToken = objectMapper.readTree(adminLogin.getResponse().getContentAsString())
                .get("token").asText();

        mockMvc.perform(get("/api/menus").param("type", "admin")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.options.length()").value(6));

        try {
            // Create user (COUSR01C)
            mockMvc.perform(post("/api/users")
                            .header("Authorization", "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {
                                      "userId": "E2ETEST1",
                                      "firstName": "E2E",
                                      "lastName": "Tester",
                                      "password": "PASS1234",
                                      "userType": "U"
                                    }
                                    """))
                    .andExpect(status().isCreated());

            // List & Fetch user (COUSR00C / COUSR02C)
            mockMvc.perform(get("/api/users")
                            .param("search", "E2ETEST1")
                            .header("Authorization", "Bearer " + adminToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.users[0].userId").value("E2ETEST1"));

            // Update user (COUSR02C)
            mockMvc.perform(put("/api/users/E2ETEST1")
                            .header("Authorization", "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {
                                      "firstName": "Updated",
                                      "lastName": "Tester",
                                      "password": "PASS1234",
                                      "userType": "A"
                                    }
                                    """))
                    .andExpect(status().isOk());

            // Delete user (COUSR03C)
            mockMvc.perform(delete("/api/users/E2ETEST1")
                            .header("Authorization", "Bearer " + adminToken))
                    .andExpect(status().isOk());

            assertThat(userRepository.findById("E2ETEST1")).isEmpty();
        } finally {
            userRepository.deleteById("E2ETEST1");
        }
    }
}
