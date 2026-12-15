package com.shopflow.payment;

import com.shopflow.entity.PaymentStatus;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.UUID;

@Component
public class MockPaymentGateway implements PaymentGateway {

    private static final String PROVIDER_NAME = "MOCK_GATEWAY";

    @Override
    public PaymentGatewayResult charge(String orderNumber, BigDecimal amount, String idempotencyKey, String simulatedOutcome) {
        String txRef = "TXN-" + UUID.randomUUID().toString().replace("-", "").substring(0, 16).toUpperCase();
        String outcome = simulatedOutcome == null ? "SUCCEED" : simulatedOutcome.trim().toUpperCase();

        return switch (outcome) {
            case "FAIL" -> new PaymentGatewayResult(
                    PaymentStatus.FAILED,
                    txRef,
                    PROVIDER_NAME,
                    "Payment declined by mock gateway"
            );
            case "PENDING" -> new PaymentGatewayResult(
                    PaymentStatus.PENDING,
                    txRef,
                    PROVIDER_NAME,
                    null
            );
            default -> new PaymentGatewayResult(
                    PaymentStatus.SUCCEEDED,
                    txRef,
                    PROVIDER_NAME,
                    null
            );
        };
    }
}
