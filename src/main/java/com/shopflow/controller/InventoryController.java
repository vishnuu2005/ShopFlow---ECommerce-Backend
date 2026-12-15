package com.shopflow.controller;

import com.shopflow.dto.ApiResponse;
import com.shopflow.dto.inventory.InventoryResponse;
import com.shopflow.dto.inventory.UpdateInventoryRequest;
import com.shopflow.inventory.InventoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@Tag(name = "Inventory", description = "Real-time inventory tracking and admin stock management")
public class InventoryController {

    private final InventoryService inventoryService;

    @GetMapping("/api/v1/inventory/{productId}")
    @Operation(summary = "Get real-time inventory for a product")
    public ResponseEntity<ApiResponse<InventoryResponse>> getInventory(@PathVariable Long productId) {
        return ResponseEntity.ok(ApiResponse.ok(inventoryService.getInventory(productId)));
    }

    @PutMapping("/api/v1/admin/inventory/{productId}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Update available stock quantity for a product (Admin only)")
    public ResponseEntity<ApiResponse<InventoryResponse>> updateInventory(
            @PathVariable Long productId,
            @Valid @RequestBody UpdateInventoryRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("Inventory updated", inventoryService.updateStock(productId, request)));
    }
}
