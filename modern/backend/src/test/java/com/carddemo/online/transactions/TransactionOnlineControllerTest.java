package com.carddemo.online.transactions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.carddemo.shared.entity.Transaction;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
class TransactionOnlineControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private OnlineTransactionRepository transactionRepository;

    @Test
    void listTransactionsPaginatesForwardAndBackwardAndValidatesSearch() throws Exception {
        // Initial page (COTRN00C: 10 rows)
        MvcResult page1Result = mockMvc.perform(get("/api/transactions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(10)))
                .andExpect(jsonPath("$.pageNum").value(1))
                .andExpect(jsonPath("$.hasNextPage").value(true))
                .andExpect(jsonPath("$.hasPrevPage").value(false))
                .andReturn();

        JsonNode page1 = objectMapper.readTree(page1Result.getResponse().getContentAsString());
        String firstIdPage1 = page1.get("firstTranId").asText();
        String lastIdPage1 = page1.get("lastTranId").asText();

        // PF7 on page 1 -> already at top
        mockMvc.perform(get("/api/transactions")
                        .param("direction", "PREV")
                        .param("cursor", firstIdPage1)
                        .param("pageNum", "1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("You are already at the top of the page..."));

        // PF8 -> page 2
        MvcResult page2Result = mockMvc.perform(get("/api/transactions")
                        .param("direction", "NEXT")
                        .param("cursor", lastIdPage1)
                        .param("pageNum", "1")
                        .param("hasNextPage", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(10)))
                .andExpect(jsonPath("$.pageNum").value(2))
                .andExpect(jsonPath("$.hasPrevPage").value(true))
                .andReturn();

        JsonNode page2 = objectMapper.readTree(page2Result.getResponse().getContentAsString());
        String firstIdPage2 = page2.get("firstTranId").asText();
        assertThat(firstIdPage2).isGreaterThan(lastIdPage1);

        // PF7 from page 2 -> back to page 1
        mockMvc.perform(get("/api/transactions")
                        .param("direction", "PREV")
                        .param("cursor", firstIdPage2)
                        .param("pageNum", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(10)))
                .andExpect(jsonPath("$.pageNum").value(1))
                .andExpect(jsonPath("$.firstTranId").value(firstIdPage1));

        // Search by numeric Tran ID
        mockMvc.perform(get("/api/transactions").param("tranId", "0000000001774260"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].tranId").value("0000000001774260"));

        // Search by non-numeric Tran ID -> exact COBOL error
        mockMvc.perform(get("/api/transactions").param("tranId", "ABC123"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Tran ID must be Numeric ..."));
    }

    @Test
    void viewTransactionReturnsDetailsAndCobolErrors() throws Exception {
        mockMvc.perform(get("/api/transactions/0000000000683580"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tranId").value("0000000000683580"))
                .andExpect(jsonPath("$.tranAmt").value(504.77))
                .andExpect(jsonPath("$.tranAmtFormatted").value("+00000504.77"))
                .andExpect(jsonPath("$.cardNum").value("4859452612877065"));

        mockMvc.perform(get("/api/transactions/view").param("tranId", ""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Tran ID can NOT be empty..."));

        mockMvc.perform(get("/api/transactions/9999999999999999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Transaction ID NOT found..."));
    }

    @Test
    void addTransactionValidatesConfirmsAndPersistsNewRecord() throws Exception {
        // F5 Copy Last Tran
        mockMvc.perform(get("/api/transactions/last"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tranTypeCd").isNotEmpty())
                .andExpect(jsonPath("$.tranAmtFormatted").isNotEmpty());

        // Missing both Account and Card
        String missingKeyJson = """
                {
                  "acctId": "",
                  "cardNum": ""
                }
                """;
        mockMvc.perform(post("/api/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(missingKeyJson))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Account or Card Number must be entered..."));

        // Bad amount format
        String badAmountJson = """
                {
                  "acctId": "00000000001",
                  "tranTypeCd": "01",
                  "tranCatCd": "0001",
                  "tranSource": "POS TERM",
                  "tranDesc": "Test Purchase",
                  "tranAmt": "123.45",
                  "origDate": "2024-06-15",
                  "procDate": "2024-06-15",
                  "merchantId": "123456789",
                  "merchantName": "Test Shop",
                  "merchantCity": "Seattle",
                  "merchantZip": "98101",
                  "confirm": "Y"
                }
                """;
        mockMvc.perform(post("/api/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(badAmountJson))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Amount should be in format -99999999.99"));

        // Invalid calendar date (Feb 30)
        String badDateJson = """
                {
                  "acctId": "00000000001",
                  "tranTypeCd": "01",
                  "tranCatCd": "0001",
                  "tranSource": "POS TERM",
                  "tranDesc": "Test Purchase",
                  "tranAmt": "+00000123.45",
                  "origDate": "2024-02-30",
                  "procDate": "2024-06-15",
                  "merchantId": "123456789",
                  "merchantName": "Test Shop",
                  "merchantCity": "Seattle",
                  "merchantZip": "98101",
                  "confirm": "Y"
                }
                """;
        mockMvc.perform(post("/api/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(badDateJson))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Orig Date - Not a valid date..."));

        // Valid payload without confirmation -> prompts for confirmation
        String unconfirmedJson = """
                {
                  "acctId": "00000000001",
                  "tranTypeCd": "01",
                  "tranCatCd": "0001",
                  "tranSource": "POS TERM",
                  "tranDesc": "Test Purchase",
                  "tranAmt": "+00000123.45",
                  "origDate": "2024-06-15",
                  "procDate": "2024-06-15",
                  "merchantId": "123456789",
                  "merchantName": "Test Shop",
                  "merchantCity": "Seattle",
                  "merchantZip": "98101",
                  "confirm": ""
                }
                """;
        mockMvc.perform(post("/api/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(unconfirmedJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.created").value(false))
                .andExpect(jsonPath("$.confirmationRequired").value(true))
                .andExpect(jsonPath("$.message").value("Confirm to add this transaction..."));

        // Confirmed add -> persists new transaction
        String confirmedJson = unconfirmedJson.replace("\"confirm\": \"\"", "\"confirm\": \"Y\"");
        MvcResult createdRes = mockMvc.perform(post("/api/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(confirmedJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.created").value(true))
                .andExpect(jsonPath("$.message", containsString("Transaction added successfully.  Your Tran ID is ")))
                .andReturn();

        String newTranId = objectMapper.readTree(createdRes.getResponse().getContentAsString())
                .get("tranId").asText();
        try {
            Transaction saved = transactionRepository.findById(newTranId).orElseThrow();
            assertThat(saved.getTranAmt()).isEqualByComparingTo("123.45");
            assertThat(saved.getTranDesc()).isEqualTo("Test Purchase");
            assertThat(saved.getMerchantId()).isEqualTo(123456789L);
        } finally {
            transactionRepository.deleteById(newTranId);
        }
    }
}
