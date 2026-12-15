package com.shopflow.service;

import com.shopflow.dto.catalog.PagedResponse;
import com.shopflow.dto.catalog.ProductRequest;
import com.shopflow.dto.catalog.ProductResponse;
import com.shopflow.entity.Category;
import com.shopflow.entity.Inventory;
import com.shopflow.entity.Product;
import com.shopflow.exception.ConflictException;
import com.shopflow.exception.ResourceNotFoundException;
import com.shopflow.mapper.CatalogMapper;
import com.shopflow.repository.CategoryRepository;
import com.shopflow.repository.ProductRepository;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static com.shopflow.config.RedisConfig.CACHE_PRODUCTS;
import static com.shopflow.config.RedisConfig.CACHE_PRODUCT_SEARCH;

@Service
@RequiredArgsConstructor
public class ProductService {

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final CatalogMapper catalogMapper;

    @Transactional(readOnly = true)
    @Cacheable(value = CACHE_PRODUCTS, key = "#id")
    public ProductResponse getProductById(Long id) {
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found with ID: " + id));
        return catalogMapper.toProductResponse(product);
    }

    @Transactional(readOnly = true)
    @Cacheable(
            value = CACHE_PRODUCT_SEARCH,
            key = "T(String).format('%s:%s:%s:%s:%s:%d:%d:%s:%s', #keyword, #categoryId, #minPrice, #maxPrice, #inStock, #page, #size, #sortBy, #sortDir)"
    )
    public PagedResponse<ProductResponse> searchProducts(
            String keyword,
            Long categoryId,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            Boolean inStock,
            int page,
            int size,
            String sortBy,
            String sortDir) {

        Sort sort = sortDir.equalsIgnoreCase("desc")
                ? Sort.by(sortBy).descending()
                : Sort.by(sortBy).ascending();
        Pageable pageable = PageRequest.of(page, size, sort);

        Specification<Product> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.isTrue(root.get("active")));

            if (keyword != null && !keyword.isBlank()) {
                String pattern = "%" + keyword.trim().toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("name")), pattern),
                        cb.like(cb.lower(root.get("description")), pattern),
                        cb.like(cb.lower(root.get("sku")), pattern)
                ));
            }
            if (categoryId != null) {
                predicates.add(cb.equal(root.get("category").get("id"), categoryId));
            }
            if (minPrice != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("price"), minPrice));
            }
            if (maxPrice != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("price"), maxPrice));
            }
            if (Boolean.TRUE.equals(inStock)) {
                Join<Product, Inventory> invJoin = root.join("inventory", JoinType.INNER);
                predicates.add(cb.greaterThan(invJoin.get("availableQuantity"), 0));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<ProductResponse> resultPage = productRepository.findAll(spec, pageable)
                .map(catalogMapper::toProductResponse);
        return PagedResponse.from(resultPage);
    }

    @Transactional
    @CacheEvict(value = {CACHE_PRODUCTS, CACHE_PRODUCT_SEARCH}, allEntries = true)
    public ProductResponse createProduct(ProductRequest request) {
        if (productRepository.existsBySkuIgnoreCase(request.getSku())) {
            throw new ConflictException("Product SKU already exists: " + request.getSku());
        }

        Category category = categoryRepository.findById(request.getCategoryId())
                .orElseThrow(() -> new ResourceNotFoundException("Category not found with ID: " + request.getCategoryId()));

        Product product = Product.builder()
                .sku(request.getSku().trim().toUpperCase())
                .name(request.getName().trim())
                .description(request.getDescription())
                .price(request.getPrice())
                .category(category)
                .active(request.getActive() == null || request.getActive())
                .build();

        Inventory inventory = Inventory.builder()
                .product(product)
                .availableQuantity(request.getInitialStock() != null ? request.getInitialStock() : 0)
                .reservedQuantity(0)
                .build();
        product.setInventory(inventory);

        Product saved = productRepository.save(product);
        return catalogMapper.toProductResponse(saved);
    }

    @Transactional
    @CacheEvict(value = {CACHE_PRODUCTS, CACHE_PRODUCT_SEARCH}, allEntries = true)
    public ProductResponse updateProduct(Long id, ProductRequest request) {
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found with ID: " + id));

        Category category = categoryRepository.findById(request.getCategoryId())
                .orElseThrow(() -> new ResourceNotFoundException("Category not found with ID: " + request.getCategoryId()));

        product.setSku(request.getSku().trim().toUpperCase());
        product.setName(request.getName().trim());
        product.setDescription(request.getDescription());
        product.setPrice(request.getPrice());
        product.setCategory(category);
        if (request.getActive() != null) {
            product.setActive(request.getActive());
        }

        return catalogMapper.toProductResponse(productRepository.save(product));
    }

    @Transactional
    @CacheEvict(value = {CACHE_PRODUCTS, CACHE_PRODUCT_SEARCH}, allEntries = true)
    public void deleteProduct(Long id) {
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found with ID: " + id));
        product.setActive(false);
        productRepository.save(product);
    }
}
