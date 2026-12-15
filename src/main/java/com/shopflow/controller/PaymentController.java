package com.shopflow.controller;

import com.shopflow.dto.ApiResponse;
import com.shopflow.dto.payment.PaymentRequest;
import com.shopflow.dto.payment.PaymentResponse;
import com.shopflow.payment.PaymentService;
import com.shopflow.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/payments")
@RequiredArgsConstructor
@Tag(name = "Payments", description = "Idempotent payment processing and payment history")
public class PaymentController {

    private final PaymentService paymentService;

    @PostMapping
    @Operation(summary = "Process payment for a pending order using an idempotency key")
    public ResponseEntity<ApiResponse<PaymentResponse>> processPayment(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody PaymentRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("Payment processed",
                paymentService.processPayment(principal.getId(), request)));
    }

    @GetMapping("/order/{orderId}")
    @Operation(summary = "List payment attempts for an order")
    public ResponseEntity<ApiResponse<List<PaymentResponse>>> getOrderPayments(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long orderId) {
        boolean isAdmin = principal.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
        return ResponseEntity.ok(ApiResponse.ok(
                paymentService.getOrderPayments(principal.getId(), orderId, isAdmin)));
    }
}
