package com.shopflow.mapper;

import com.shopflow.dto.catalog.CategoryResponse;
import com.shopflow.dto.catalog.ProductResponse;
import com.shopflow.entity.Category;
import com.shopflow.entity.Inventory;
import com.shopflow.entity.Product;
import org.springframework.stereotype.Component;

@Component
public class CatalogMapper {

    public CategoryResponse toCategoryResponse(Category category) {
        return CategoryResponse.builder()
                .id(category.getId())
                .name(category.getName())
                .slug(category.getSlug())
                .description(category.getDescription())
                .createdAt(category.getCreatedAt())
                .build();
    }

    public ProductResponse toProductResponse(Product product) {
        Inventory inventory = product.getInventory();
        int available = inventory != null ? inventory.getAvailableQuantity() : 0;

        return ProductResponse.builder()
                .id(product.getId())
                .sku(product.getSku())
                .name(product.getName())
                .description(product.getDescription())
                .price(product.getPrice())
                .categoryId(product.getCategory().getId())
                .categoryName(product.getCategory().getName())
                .categorySlug(product.getCategory().getSlug())
                .active(product.isActive())
                .availableQuantity(available)
                .inStock(product.isActive() && available > 0)
                .createdAt(product.getCreatedAt())
                .updatedAt(product.getUpdatedAt())
                .build();
    }
}
