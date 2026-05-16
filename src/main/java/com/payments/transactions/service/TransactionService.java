package com.payments.transactions.service;

import com.payments.transactions.client.TreasuryExchangeRateClient;
import com.payments.transactions.dto.ConvertedTransactionResponse;
import com.payments.transactions.dto.TransactionRequest;
import com.payments.transactions.dto.TransactionResponse;
import com.payments.transactions.exception.CurrencyConversionUnavailableException;
import com.payments.transactions.exception.TransactionNotFoundException;
import com.payments.transactions.model.PurchaseTransaction;
import com.payments.transactions.repository.TransactionRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;

@Service
public class TransactionService {

    private final TransactionRepository repository;
    private final TreasuryExchangeRateClient exchangeRateClient;

    public TransactionService(TransactionRepository repository, TreasuryExchangeRateClient exchangeRateClient) {
        this.repository = repository;
        this.exchangeRateClient = exchangeRateClient;
    }

    public TransactionResponse store(TransactionRequest request) {
        // round to nearest cent before saving
        BigDecimal rounded = request.getAmountUsd().setScale(2, RoundingMode.HALF_UP);

        PurchaseTransaction tx = new PurchaseTransaction(
                request.getDescription(),
                request.getTransactionDate(),
                rounded
        );
        repository.save(tx);

        return new TransactionResponse(tx.getId(), tx.getDescription(), tx.getTransactionDate(), tx.getAmountUsd());
    }

    public ConvertedTransactionResponse retrieve(String id, String currency) {
        UUID uuid;
        try {
            uuid = UUID.fromString(id);
        } catch (IllegalArgumentException e) {
            throw new TransactionNotFoundException(id);
        }

        PurchaseTransaction tx = repository.findById(uuid)
                .orElseThrow(() -> new TransactionNotFoundException(id));

        BigDecimal rate = exchangeRateClient.getExchangeRate(currency, tx.getTransactionDate())
                .orElseThrow(() -> new CurrencyConversionUnavailableException(currency));

        BigDecimal converted = tx.getAmountUsd()
                .multiply(rate)
                .setScale(2, RoundingMode.HALF_UP);

        ConvertedTransactionResponse response = new ConvertedTransactionResponse();
        response.setId(tx.getId());
        response.setDescription(tx.getDescription());
        response.setTransactionDate(tx.getTransactionDate());
        response.setOriginalAmountUsd(tx.getAmountUsd());
        response.setTargetCurrency(currency);
        response.setExchangeRate(rate);
        response.setConvertedAmount(converted);

        return response;
    }
}
