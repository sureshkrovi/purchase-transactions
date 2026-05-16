package com.payments.transactions.exception;

public class TransactionNotFoundException extends RuntimeException {
    public TransactionNotFoundException(String id) {
        super("No transaction found with id: " + id);
    }
}
