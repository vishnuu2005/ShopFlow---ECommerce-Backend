package com.shopflow.payment;

import com.shopflow.entity.PaymentStatus;

public record PaymentGatewayResult(
        PaymentStatus status,
        String transactionReference,
        String provider,
        String failureReason
) {
}
