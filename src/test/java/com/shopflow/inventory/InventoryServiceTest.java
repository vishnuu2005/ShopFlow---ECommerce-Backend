package com.shopflow.inventory;

import com.shopflow.entity.Inventory;
import com.shopflow.entity.Product;
import com.shopflow.exception.InsufficientStockException;
import com.shopflow.exception.ResourceNotFoundException;
import com.shopflow.repository.InventoryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InventoryServiceTest {

    @Mock
    private InventoryRepository inventoryRepository;

    @InjectMocks
    private InventoryService inventoryService;

    private Inventory inventory;

    @BeforeEach
    void setUp() {
        Product product = Product.builder().id(1L).name("Wireless Mouse").sku("WM-001").build();
        inventory = Inventory.builder()
                .id(10L)
                .product(product)
                .availableQuantity(5)
                .reservedQuantity(1)
                .version(0L)
                .build();
    }

    @Test
    void reserveStock_shouldSucceedWhenAtomicUpdateReturnsOne() {
        when(inventoryRepository.reserveStockAtomic(1L, 3)).thenReturn(1);

        inventoryService.reserveStock(1L, 3);

        verify(inventoryRepository).reserveStockAtomic(1L, 3);
        verify(inventoryRepository, never()).findByProductId(any());
    }

    @Test
    void reserveStock_shouldThrowWhenInsufficientAvailable() {
        when(inventoryRepository.reserveStockAtomic(1L, 10)).thenReturn(0);
        when(inventoryRepository.findByProductId(1L)).thenReturn(Optional.of(inventory));

        assertThatThrownBy(() -> inventoryService.reserveStock(1L, 10))
                .isInstanceOf(InsufficientStockException.class)
                .hasMessageContaining("Insufficient stock");
    }

    @Test
    void releaseReservedStock_shouldThrowWhenInventoryMissing() {
        when(inventoryRepository.releaseReservedStockAtomic(99L, 1)).thenReturn(0);

        assertThatThrownBy(() -> inventoryService.releaseReservedStock(99L, 1))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void commitReservedStock_shouldDelegateToAtomicUpdate() {
        when(inventoryRepository.commitReservedStockAtomic(1L, 1)).thenReturn(1);

        inventoryService.commitReservedStock(1L, 1);

        verify(inventoryRepository).commitReservedStockAtomic(1L, 1);
    }
}
