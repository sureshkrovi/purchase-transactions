package com.payments.transactions;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import com.payments.transactions.dto.TransactionRequest;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.LocalDate;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Full-stack integration test — boots the real Spring context with H2 and
 * a WireMock stand-in for the Treasury API.
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class TransactionIntegrationTest {

    static WireMockServer wireMock = new WireMockServer(WireMockConfiguration.options().dynamicPort());

    @BeforeAll
    static void startWireMock() {
        wireMock.start();
    }

    @AfterAll
    static void stopWireMock() {
        wireMock.stop();
    }

    @DynamicPropertySource
    static void overrideTreasuryUrl(DynamicPropertyRegistry registry) {
        registry.add("treasury.api.base-url", () -> "http://localhost:" + wireMock.port());
    }

    @Autowired
    MockMvc mockMvc;

    @Autowired
    ObjectMapper objectMapper;

    @Test
    void fullFlow_storeAndRetrieveWithConversion() throws Exception {
        // Step 1 — store a transaction
        TransactionRequest req = new TransactionRequest();
        req.setDescription("Business lunch");
        req.setTransactionDate(LocalDate.of(2024, 3, 10));
        req.setAmountUsd(new BigDecimal("85.00"));

        MvcResult createResult = mockMvc.perform(post("/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.amountUsd").value(85.00))
                .andReturn();

        String body = createResult.getResponse().getContentAsString();
        String id = objectMapper.readTree(body).get("id").asText();

        // Step 2 — stub the Treasury API
        wireMock.stubFor(get(anyUrl())
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("""
                                {
                                  "data": [
                                    { "exchange_rate": "1.3500", "record_date": "2024-03-01", "currency": "Canada-Dollar" }
                                  ]
                                }
                                """)));

        // Step 3 — retrieve with currency conversion
        mockMvc.perform(get("/transactions/" + id).param("currency", "Canada-Dollar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.description").value("Business lunch"))
                .andExpect(jsonPath("$.originalAmountUsd").value(85.00))
                .andExpect(jsonPath("$.exchangeRate").value(1.35))
                .andExpect(jsonPath("$.convertedAmount").value(114.75));
    }

    @Test
    void store_roundsAmountToNearestCent() throws Exception {
        TransactionRequest req = new TransactionRequest();
        req.setDescription("Coffee");
        req.setTransactionDate(LocalDate.of(2024, 1, 5));
        req.setAmountUsd(new BigDecimal("3.556"));  // should round to 3.56

        mockMvc.perform(post("/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.amountUsd").value(3.56));
    }

    @Test
    void retrieve_returnsError_whenNoRateWithinSixMonths() throws Exception {
        TransactionRequest req = new TransactionRequest();
        req.setDescription("Flight ticket");
        req.setTransactionDate(LocalDate.of(2024, 2, 1));
        req.setAmountUsd(new BigDecimal("450.00"));

        MvcResult createResult = mockMvc.perform(post("/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();

        String id = objectMapper.readTree(createResult.getResponse().getContentAsString()).get("id").asText();

        wireMock.stubFor(get(anyUrl())
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("""{ "data": [] }""")));

        mockMvc.perform(get("/transactions/" + id).param("currency", "Unknown-Currency"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error", containsString("cannot be converted")));
    }

    @Test
    void store_returnsBadRequest_whenDescriptionExceeds50Chars() throws Exception {
        TransactionRequest req = new TransactionRequest();
        req.setDescription("A".repeat(51));
        req.setTransactionDate(LocalDate.of(2024, 1, 1));
        req.setAmountUsd(new BigDecimal("10.00"));

        mockMvc.perform(post("/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void retrieve_returns404_forUnknownId() throws Exception {
        mockMvc.perform(get("/transactions/00000000-0000-0000-0000-000000000000")
                        .param("currency", "Canada-Dollar"))
                .andExpect(status().isNotFound());
    }
}
