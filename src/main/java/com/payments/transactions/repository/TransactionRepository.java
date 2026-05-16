package com.payments.transactions.repository;

import com.payments.transactions.model.PurchaseTransaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface TransactionRepository extends JpaRepository<PurchaseTransaction, UUID> {
}
