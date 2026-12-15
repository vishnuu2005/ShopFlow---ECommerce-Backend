package com.shopflow.payment;

import java.math.BigDecimal;

public interface PaymentGateway {
    PaymentGatewayResult charge(String orderNumber, BigDecimal amount, String idempotencyKey, String simulatedOutcome);
}
