package com.shopflow.repository;

import com.shopflow.entity.Payment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PaymentRepository extends JpaRepository<Payment, Long> {
    Optional<Payment> findByIdempotencyKey(String idempotencyKey);
    Optional<Payment> findByTransactionReference(String transactionReference);
    List<Payment> findByOrderIdOrderByCreatedAtDesc(Long orderId);
}
