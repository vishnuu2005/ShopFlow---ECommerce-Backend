package com.shopflow.inventory;

import com.shopflow.dto.inventory.InventoryResponse;
import com.shopflow.dto.inventory.UpdateInventoryRequest;
import com.shopflow.entity.Inventory;
import com.shopflow.exception.InsufficientStockException;
import com.shopflow.exception.ResourceNotFoundException;
import com.shopflow.repository.InventoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.shopflow.config.RedisConfig.CACHE_PRODUCTS;
import static com.shopflow.config.RedisConfig.CACHE_PRODUCT_SEARCH;

@Service
@RequiredArgsConstructor
public class InventoryService {

    private final InventoryRepository inventoryRepository;

    @Transactional(readOnly = true)
    public InventoryResponse getInventory(Long productId) {
        Inventory inventory = inventoryRepository.findByProductId(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Inventory not found for product ID: " + productId));
        return toResponse(inventory);
    }

    @Transactional
    @CacheEvict(value = {CACHE_PRODUCTS, CACHE_PRODUCT_SEARCH}, allEntries = true)
    public InventoryResponse updateStock(Long productId, UpdateInventoryRequest request) {
        Inventory inventory = inventoryRepository.findByProductIdForUpdate(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Inventory not found for product ID: " + productId));
        inventory.setAvailableQuantity(request.getAvailableQuantity());
        Inventory saved = inventoryRepository.save(inventory);
        return toResponse(saved);
    }

    /**
     * Atomically reserves stock using a conditional database update to prevent overselling under concurrency.
     */
    @Transactional
    @CacheEvict(value = {CACHE_PRODUCTS, CACHE_PRODUCT_SEARCH}, allEntries = true)
    public void reserveStock(Long productId, int quantity) {
        int updated = inventoryRepository.reserveStockAtomic(productId, quantity);
        if (updated == 0) {
            Inventory inventory = inventoryRepository.findByProductId(productId)
                    .orElseThrow(() -> new ResourceNotFoundException("Inventory not found for product ID: " + productId));
            throw new InsufficientStockException(
                    "Insufficient stock for product '" + inventory.getProduct().getName()
                            + "'. Available: " + inventory.getAvailableQuantity() + ", requested: " + quantity);
        }
    }

    /**
     * Finalizes reserved stock once payment succeeds.
     */
    @Transactional
    public void commitReservedStock(Long productId, int quantity) {
        int updated = inventoryRepository.commitReservedStockAtomic(productId, quantity);
        if (updated == 0) {
            throw new ResourceNotFoundException("Inventory not found for product ID: " + productId);
        }
    }

    /**
     * Releases reserved stock back to available quantity when payment fails, checkout expires, or a PENDING order is cancelled.
     */
    @Transactional
    @CacheEvict(value = {CACHE_PRODUCTS, CACHE_PRODUCT_SEARCH}, allEntries = true)
    public void releaseReservedStock(Long productId, int quantity) {
        int updated = inventoryRepository.releaseReservedStockAtomic(productId, quantity);
        if (updated == 0) {
            throw new ResourceNotFoundException("Inventory not found for product ID: " + productId);
        }
    }

    /**
     * Restores stock when a confirmed/processing order is cancelled.
     */
    @Transactional
    @CacheEvict(value = {CACHE_PRODUCTS, CACHE_PRODUCT_SEARCH}, allEntries = true)
    public void restoreAvailableStock(Long productId, int quantity) {
        int updated = inventoryRepository.restoreAvailableStockAtomic(productId, quantity);
        if (updated == 0) {
            throw new ResourceNotFoundException("Inventory not found for product ID: " + productId);
        }
    }

    private InventoryResponse toResponse(Inventory inventory) {
        return InventoryResponse.builder()
                .productId(inventory.getProduct().getId())
                .productSku(inventory.getProduct().getSku())
                .productName(inventory.getProduct().getName())
                .availableQuantity(inventory.getAvailableQuantity())
                .reservedQuantity(inventory.getReservedQuantity())
                .updatedAt(inventory.getUpdatedAt())
                .build();
    }
}
