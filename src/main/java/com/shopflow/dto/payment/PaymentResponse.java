package com.shopflow.dto.payment;

import com.shopflow.entity.PaymentStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PaymentResponse {
    private Long id;
    private Long orderId;
    private String orderNumber;
    private String transactionReference;
    private String idempotencyKey;
    private BigDecimal amount;
    private PaymentStatus status;
    private String provider;
    private String failureReason;
    private Instant createdAt;
}
