package com.shopflow.controller;

import com.shopflow.dto.ApiResponse;
import com.shopflow.dto.cart.AddToCartRequest;
import com.shopflow.dto.cart.CartResponse;
import com.shopflow.dto.cart.UpdateCartItemRequest;
import com.shopflow.security.UserPrincipal;
import com.shopflow.service.CartService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/cart")
@RequiredArgsConstructor
@Tag(name = "Shopping Cart", description = "Authenticated user shopping cart management")
public class CartController {

    private final CartService cartService;

    @GetMapping
    @Operation(summary = "View current user's shopping cart")
    public ResponseEntity<ApiResponse<CartResponse>> getCart(@AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(ApiResponse.ok(cartService.getCart(principal.getId())));
    }

    @PostMapping("/items")
    @Operation(summary = "Add a product to the shopping cart")
    public ResponseEntity<ApiResponse<CartResponse>> addItem(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody AddToCartRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("Item added to cart", cartService.addItem(principal.getId(), request)));
    }

    @PutMapping("/items/{productId}")
    @Operation(summary = "Update item quantity in the shopping cart")
    public ResponseEntity<ApiResponse<CartResponse>> updateItem(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long productId,
            @Valid @RequestBody UpdateCartItemRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("Cart item updated",
                cartService.updateItemQuantity(principal.getId(), productId, request)));
    }

    @DeleteMapping("/items/{productId}")
    @Operation(summary = "Remove a product from the shopping cart")
    public ResponseEntity<ApiResponse<CartResponse>> removeItem(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long productId) {
        return ResponseEntity.ok(ApiResponse.ok("Item removed from cart",
                cartService.removeItem(principal.getId(), productId)));
    }

    @DeleteMapping
    @Operation(summary = "Clear all items from the shopping cart")
    public ResponseEntity<ApiResponse<Void>> clearCart(@AuthenticationPrincipal UserPrincipal principal) {
        cartService.clearCart(principal.getId());
        return ResponseEntity.ok(ApiResponse.ok("Cart cleared", null));
    }
}
