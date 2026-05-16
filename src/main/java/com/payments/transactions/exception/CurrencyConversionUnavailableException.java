package com.payments.transactions.exception;

public class CurrencyConversionUnavailableException extends RuntimeException {
    public CurrencyConversionUnavailableException(String currency) {
        super("No exchange rate available within 6 months for currency: " + currency
                + ". Purchase cannot be converted.");
    }
}
