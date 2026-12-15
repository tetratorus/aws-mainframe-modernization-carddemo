package com.carddemo.online.accounts;

import com.carddemo.online.accounts.CardDtos.CardActionSelectionRequest;
import com.carddemo.online.accounts.CardDtos.CardDetailResponse;
import com.carddemo.online.accounts.CardDtos.CardEditablePayload;
import com.carddemo.online.accounts.CardDtos.CardListResponse;
import com.carddemo.online.accounts.CardDtos.CardUpdateRequest;
import com.carddemo.online.accounts.CardDtos.RowAction;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CardOnlineIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void cardListPaginatesSevenRowsPerPageWithForwardAndBackwardKeys() throws Exception {
        // Page 1
        MvcResult page1Res = mockMvc.perform(get("/api/cards"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(7)))
                .andExpect(jsonPath("$.pageNum", is(1)))
                .andExpect(jsonPath("$.pageSize", is(7)))
                .andExpect(jsonPath("$.hasNextPage", is(true)))
                .andExpect(jsonPath("$.hasPrevPage", is(false)))
                .andExpect(jsonPath("$.message", is("TYPE S FOR DETAIL, U TO UPDATE ANY RECORD")))
                .andReturn();
        CardListResponse page1 = objectMapper.readValue(
                page1Res.getResponse().getContentAsString(),
                CardListResponse.class
        );

        // PF8 -> Page 2
        MvcResult page2Res = mockMvc.perform(get("/api/cards")
                        .param("direction", "NEXT")
                        .param("cursor", page1.lastCardNum())
                        .param("pageNum", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(7)))
                .andExpect(jsonPath("$.pageNum", is(2)))
                .andExpect(jsonPath("$.hasPrevPage", is(true)))
                .andReturn();
        CardListResponse page2 = objectMapper.readValue(
                page2Res.getResponse().getContentAsString(),
                CardListResponse.class
        );
        assertNotEquals(page1.firstCardNum(), page2.firstCardNum());

        // PF7 -> Back to Page 1
        MvcResult backRes = mockMvc.perform(get("/api/cards")
                        .param("direction", "PREV")
                        .param("cursor", page2.firstCardNum())
                        .param("pageNum", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pageNum", is(1)))
                .andReturn();
        CardListResponse backToPage1 = objectMapper.readValue(
                backRes.getResponse().getContentAsString(),
                CardListResponse.class
        );
        assertEquals(page1.firstCardNum(), backToPage1.firstCardNum());
    }

    @Test
    void cardListFilteringAndRowActionValidationMatchCobol() throws Exception {
        mockMvc.perform(get("/api/cards").param("acctId", "ABC"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", is("ACCOUNT FILTER,IF SUPPLIED MUST BE A 11 DIGIT NUMBER")));

        mockMvc.perform(get("/api/cards").param("acctId", "00000000050"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].cardNum", is("0500024453765740")));

        // Single S action -> COCRDSLC
        mockMvc.perform(post("/api/cards/action")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CardActionSelectionRequest(List.of(
                                new RowAction("0500024453765740", 50L, "S")
                        )))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.targetProgram", is("COCRDSLC")));

        // Multiple selections -> error
        mockMvc.perform(post("/api/cards/action")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CardActionSelectionRequest(List.of(
                                new RowAction("0500024453765740", 50L, "S"),
                                new RowAction("0683586198171516", 27L, "U")
                        )))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", is("PLEASE SELECT ONLY ONE RECORD TO VIEW OR UPDATE")));

        // Invalid action code -> error
        mockMvc.perform(post("/api/cards/action")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CardActionSelectionRequest(List.of(
                                new RowAction("0500024453765740", 50L, "X")
                        )))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", is("INVALID ACTION CODE")));
    }

    @Test
    void cardDetailAndUpdatePreserveCobolValidationAndOptimisticConcurrency() throws Exception {
        // Detail lookup (COCRDSLC)
        MvcResult detailRes = mockMvc.perform(get("/api/cards/detail")
                        .param("acctId", "00000000050")
                        .param("cardNum", "0500024453765740"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transactionId", is("CCDL")))
                .andExpect(jsonPath("$.embossedName", is("Aniya Von")))
                .andExpect(jsonPath("$.expiryDay", is("09")))
                .andReturn();

        CardDetailResponse fetched = objectMapper.readValue(
                detailRes.getResponse().getContentAsString(),
                CardDetailResponse.class
        );
        CardEditablePayload orig = fetched.editable();

        // Missing acctId on /detail
        mockMvc.perform(get("/api/cards/detail").param("cardNum", "0500024453765740"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", is("Account number not provided")));

        // Invalid card name
        mockMvc.perform(put("/api/cards/0500024453765740")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CardUpdateRequest(
                                "00000000050",
                                orig,
                                new CardEditablePayload("Aniya123", "Y", "05", "2028")
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", is("Card name can only contain alphabets and spaces")));

        // No-change detection
        mockMvc.perform(put("/api/cards/0500024453765740")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CardUpdateRequest(
                                "00000000050", orig, orig
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", is("No change detected with respect to values fetched.")));

        // Successful update preserving day ("09")
        mockMvc.perform(put("/api/cards/0500024453765740")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CardUpdateRequest(
                                "00000000050",
                                orig,
                                new CardEditablePayload("Aniya Von Updated", "N", "11", "2029")
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message", is("Changes committed to database")))
                .andExpect(jsonPath("$.expirationDate", is("2029-11-09")))
                .andExpect(jsonPath("$.activeStatus", is("N")));

        // Optimistic concurrency conflict with stale original
        mockMvc.perform(put("/api/cards/0500024453765740")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CardUpdateRequest(
                                "00000000050",
                                orig,
                                new CardEditablePayload("Another Name", "Y", "12", "2030")
                        ))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", is("Record changed by some one else. Please review")))
                .andExpect(jsonPath("$.latestData.embossedName", is("Aniya Von Updated")));
    }
}
