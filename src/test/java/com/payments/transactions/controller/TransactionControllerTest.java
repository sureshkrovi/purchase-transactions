package com.payments.transactions.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.payments.transactions.dto.TransactionRequest;
import com.payments.transactions.dto.ConvertedTransactionResponse;
import com.payments.transactions.dto.TransactionResponse;
import com.payments.transactions.service.TransactionService;
import com.payments.transactions.exception.CurrencyConversionUnavailableException;
import com.payments.transactions.exception.TransactionNotFoundException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(TransactionController.class)
class TransactionControllerTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    ObjectMapper mapper;

    @MockBean
    TransactionService service;

    @Test
    void createTransaction_returnsCreated() throws Exception {
        TransactionRequest req = buildRequest("Coffee shop", "2024-01-15", "12.50");

        UUID id = UUID.randomUUID();
        TransactionResponse resp = new TransactionResponse(id, "Coffee shop", LocalDate.of(2024, 1, 15), new BigDecimal("12.50"));
        when(service.store(any())).thenReturn(resp);

        mockMvc.perform(post("/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.amountUsd").value(12.50));
    }

    @Test
    void createTransaction_descriptionTooLong_returnsBadRequest() throws Exception {
        TransactionRequest req = buildRequest("A".repeat(51), "2024-01-15", "10.00");

        mockMvc.perform(post("/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void createTransaction_negativeAmount_returnsBadRequest() throws Exception {
        TransactionRequest req = buildRequest("Buy something", "2024-01-15", "-5.00");

        mockMvc.perform(post("/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void retrieveTransaction_withCurrency_returnsConverted() throws Exception {
        UUID id = UUID.randomUUID();
        ConvertedTransactionResponse resp = new ConvertedTransactionResponse();
        resp.setId(id);
        resp.setDescription("Coffee shop");
        resp.setTransactionDate(LocalDate.of(2024, 1, 15));
        resp.setOriginalAmountUsd(new BigDecimal("12.50"));
        resp.setTargetCurrency("CAD");
        resp.setExchangeRate(new BigDecimal("1.35"));
        resp.setConvertedAmount(new BigDecimal("16.88"));

        when(service.retrieve(eq(id.toString()), eq("CAD"))).thenReturn(resp);

        mockMvc.perform(get("/transactions/" + id).param("currency", "CAD"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.targetCurrency").value("CAD"))
                .andExpect(jsonPath("$.convertedAmount").value(16.88));
    }

    @Test
    void retrieveTransaction_notFound_returns404() throws Exception {
        String id = UUID.randomUUID().toString();
        when(service.retrieve(eq(id), any())).thenThrow(new TransactionNotFoundException(id));

        mockMvc.perform(get("/transactions/" + id).param("currency", "CAD"))
                .andExpect(status().isNotFound());
    }

    @Test
    void retrieveTransaction_noRateAvailable_returns422() throws Exception {
        String id = UUID.randomUUID().toString();
        when(service.retrieve(eq(id), eq("XYZ"))).thenThrow(new CurrencyConversionUnavailableException("XYZ"));

        mockMvc.perform(get("/transactions/" + id).param("currency", "XYZ"))
                .andExpect(status().isUnprocessableEntity());
    }

    // helpers

    private TransactionRequest buildRequest(String desc, String date, String amount) {
        TransactionRequest r = new TransactionRequest();
        r.setDescription(desc);
        r.setTransactionDate(LocalDate.parse(date));
        r.setAmountUsd(new BigDecimal(amount));
        return r;
    }
}
