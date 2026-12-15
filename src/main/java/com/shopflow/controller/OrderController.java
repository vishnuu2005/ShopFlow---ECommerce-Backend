package com.shopflow.controller;

import com.shopflow.dto.ApiResponse;
import com.shopflow.dto.catalog.PagedResponse;
import com.shopflow.dto.order.CheckoutRequest;
import com.shopflow.dto.order.OrderResponse;
import com.shopflow.dto.order.UpdateOrderStatusRequest;
import com.shopflow.security.UserPrincipal;
import com.shopflow.service.OrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@Tag(name = "Orders & Checkout", description = "Transactional checkout, order tracking, cancellation, and admin fulfillment")
public class OrderController {

    private final OrderService orderService;

    @PostMapping("/api/v1/checkout")
    @Operation(summary = "Create an order from the shopping cart and reserve inventory")
    public ResponseEntity<ApiResponse<OrderResponse>> checkout(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody CheckoutRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Order placed successfully", orderService.checkout(principal.getId(), request)));
    }

    @GetMapping("/api/v1/orders")
    @Operation(summary = "List authenticated user's orders")
    public ResponseEntity<ApiResponse<PagedResponse<OrderResponse>>> getMyOrders(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ApiResponse.ok(orderService.getUserOrders(principal.getId(), page, size)));
    }

    @GetMapping("/api/v1/orders/{orderId}")
    @Operation(summary = "Get order details by ID")
    public ResponseEntity<ApiResponse<OrderResponse>> getOrder(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long orderId) {
        boolean isAdmin = hasAdminRole(principal);
        return ResponseEntity.ok(ApiResponse.ok(orderService.getOrderById(principal.getId(), orderId, isAdmin)));
    }

    @PostMapping("/api/v1/orders/{orderId}/cancel")
    @Operation(summary = "Cancel an eligible order and restore inventory")
    public ResponseEntity<ApiResponse<OrderResponse>> cancelOrder(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long orderId) {
        boolean isAdmin = hasAdminRole(principal);
        return ResponseEntity.ok(ApiResponse.ok("Order cancelled",
                orderService.cancelOrder(principal.getId(), orderId, isAdmin)));
    }

    @PatchMapping("/api/v1/admin/orders/{orderId}/status")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Advance or update order fulfillment status (Admin only)")
    public ResponseEntity<ApiResponse<OrderResponse>> updateStatus(
            @PathVariable Long orderId,
            @Valid @RequestBody UpdateOrderStatusRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("Order status updated",
                orderService.updateOrderStatus(orderId, request.getStatus())));
    }

    private boolean hasAdminRole(UserPrincipal principal) {
        return principal.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
    }
}
