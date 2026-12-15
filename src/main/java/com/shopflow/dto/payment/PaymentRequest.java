package com.shopflow.dto.payment;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class PaymentRequest {

    @NotNull(message = "Order ID is required")
    private Long orderId;

    @NotBlank(message = "Idempotency key is required")
    private String idempotencyKey;

    /**
     * Optional simulation outcome for local/dev mock gateway: "SUCCEED" (default), "FAIL", or "PENDING".
     */
    private String simulatedOutcome = "SUCCEED";
}
