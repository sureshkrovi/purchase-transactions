package com.payments.transactions.controller;

import com.payments.transactions.dto.ConvertedTransactionResponse;
import com.payments.transactions.dto.TransactionRequest;
import com.payments.transactions.dto.TransactionResponse;
import com.payments.transactions.service.TransactionService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/transactions")
public class TransactionController {

    private final TransactionService service;

    public TransactionController(TransactionService service) {
        this.service = service;
    }

    /**
     * POST /transactions
     * Accepts a new purchase and persists it.
     */
    @PostMapping
    public ResponseEntity<TransactionResponse> create(@Valid @RequestBody TransactionRequest request) {
        TransactionResponse saved = service.store(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    /**
     * GET /transactions/{id}?currency=CAD
     * Returns the stored transaction converted to the requested currency.
     */
    @GetMapping("/{id}")
    public ResponseEntity<ConvertedTransactionResponse> retrieve(
            @PathVariable String id,
            @RequestParam String currency) {
        ConvertedTransactionResponse result = service.retrieve(id, currency);
        return ResponseEntity.ok(result);
    }
}
