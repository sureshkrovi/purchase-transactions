package com.payments.transactions.service;

import com.payments.transactions.client.TreasuryExchangeRateClient;
import com.payments.transactions.dto.ConvertedTransactionResponse;
import com.payments.transactions.dto.TransactionRequest;
import com.payments.transactions.dto.TransactionResponse;
import com.payments.transactions.exception.CurrencyConversionUnavailableException;
import com.payments.transactions.exception.TransactionNotFoundException;
import com.payments.transactions.model.PurchaseTransaction;
import com.payments.transactions.repository.TransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class TransactionServiceTest {

    TransactionRepository repository;
    TreasuryExchangeRateClient exchangeClient;
    TransactionService service;

    @BeforeEach
    void setUp() {
        repository = mock(TransactionRepository.class);
        exchangeClient = mock(TreasuryExchangeRateClient.class);
        service = new TransactionService(repository, exchangeClient);
    }

    @Test
    void store_savesAndReturnsTransaction() {
        TransactionRequest req = buildRequest("Lunch", "2024-03-10", "15.756");

        PurchaseTransaction saved = new PurchaseTransaction("Lunch", LocalDate.of(2024, 3, 10), new BigDecimal("15.76"));
        when(repository.save(any())).thenReturn(saved);

        TransactionResponse result = service.store(req);

        assertThat(result.getDescription()).isEqualTo("Lunch");
        // amount should be rounded to 2 decimal places
        assertThat(result.getAmountUsd()).isEqualByComparingTo("15.76");
    }

    @Test
    void retrieve_convertsCorrectly() {
        UUID id = UUID.randomUUID();
        PurchaseTransaction tx = buildTx(id, "Coffee", LocalDate.of(2024, 1, 10), "10.00");

        when(repository.findById(id)).thenReturn(Optional.of(tx));
        when(exchangeClient.getExchangeRate("EUR", LocalDate.of(2024, 1, 10)))
                .thenReturn(Optional.of(new BigDecimal("0.92")));

        ConvertedTransactionResponse result = service.retrieve(id.toString(), "EUR");

        assertThat(result.getConvertedAmount()).isEqualByComparingTo("9.20");
        assertThat(result.getExchangeRate()).isEqualByComparingTo("0.92");
    }

    @Test
    void retrieve_roundsConvertedAmountToTwoDecimalPlaces() {
        UUID id = UUID.randomUUID();
        PurchaseTransaction tx = buildTx(id, "Groceries", LocalDate.of(2024, 2, 1), "100.00");

        when(repository.findById(id)).thenReturn(Optional.of(tx));
        when(exchangeClient.getExchangeRate("JPY", any())).thenReturn(Optional.of(new BigDecimal("149.523")));

        ConvertedTransactionResponse result = service.retrieve(id.toString(), "JPY");

        // 100 * 149.523 = 14952.3 -> rounded to 14952.30
        assertThat(result.getConvertedAmount()).isEqualByComparingTo("14952.30");
    }

    @Test
    void retrieve_throwsWhenTransactionNotFound() {
        UUID id = UUID.randomUUID();
        when(repository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.retrieve(id.toString(), "CAD"))
                .isInstanceOf(TransactionNotFoundException.class);
    }

    @Test
    void retrieve_throwsWhenNoRateAvailable() {
        UUID id = UUID.randomUUID();
        PurchaseTransaction tx = buildTx(id, "Hotel", LocalDate.of(2023, 6, 1), "250.00");

        when(repository.findById(id)).thenReturn(Optional.of(tx));
        when(exchangeClient.getExchangeRate(any(), any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.retrieve(id.toString(), "XYZ"))
                .isInstanceOf(CurrencyConversionUnavailableException.class)
                .hasMessageContaining("XYZ");
    }

    @Test
    void retrieve_throwsWhenIdIsNotValidUUID() {
        assertThatThrownBy(() -> service.retrieve("not-a-uuid", "CAD"))
                .isInstanceOf(TransactionNotFoundException.class);
    }

    // helpers

    private TransactionRequest buildRequest(String desc, String date, String amount) {
        TransactionRequest r = new TransactionRequest();
        r.setDescription(desc);
        r.setTransactionDate(LocalDate.parse(date));
        r.setAmountUsd(new BigDecimal(amount));
        return r;
    }

    private PurchaseTransaction buildTx(UUID id, String desc, LocalDate date, String amount) {
        PurchaseTransaction tx = new PurchaseTransaction(desc, date, new BigDecimal(amount));
        // reflectively set id since @PrePersist only fires during JPA save
        try {
            var field = PurchaseTransaction.class.getDeclaredField("id");
            field.setAccessible(true);
            field.set(tx, id);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        return tx;
    }
}
