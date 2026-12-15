package com.shopflow.dto.inventory;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InventoryResponse {
    private Long productId;
    private String productSku;
    private String productName;
    private int availableQuantity;
    private int reservedQuantity;
    private Instant updatedAt;
}
