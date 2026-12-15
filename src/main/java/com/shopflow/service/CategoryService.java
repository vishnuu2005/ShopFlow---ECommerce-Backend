package com.shopflow.service;

import com.shopflow.dto.catalog.CategoryRequest;
import com.shopflow.dto.catalog.CategoryResponse;
import com.shopflow.entity.Category;
import com.shopflow.exception.ConflictException;
import com.shopflow.exception.ResourceNotFoundException;
import com.shopflow.mapper.CatalogMapper;
import com.shopflow.repository.CategoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

import static com.shopflow.config.RedisConfig.CACHE_CATEGORIES;

@Service
@RequiredArgsConstructor
public class CategoryService {

    private final CategoryRepository categoryRepository;
    private final CatalogMapper catalogMapper;

    @Transactional(readOnly = true)
    @Cacheable(value = CACHE_CATEGORIES, key = "'all'")
    public List<CategoryResponse> getAllCategories() {
        return categoryRepository.findAll().stream()
                .map(catalogMapper::toCategoryResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    @Cacheable(value = CACHE_CATEGORIES, key = "#id")
    public CategoryResponse getCategoryById(Long id) {
        Category category = categoryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found with ID: " + id));
        return catalogMapper.toCategoryResponse(category);
    }

    @Transactional
    @CacheEvict(value = CACHE_CATEGORIES, allEntries = true)
    public CategoryResponse createCategory(CategoryRequest request) {
        String name = request.getName().trim();
        String slug = resolveSlug(request.getSlug(), name);

        if (categoryRepository.existsByNameIgnoreCase(name)) {
            throw new ConflictException("Category name already exists: " + name);
        }
        if (categoryRepository.existsBySlugIgnoreCase(slug)) {
            throw new ConflictException("Category slug already exists: " + slug);
        }

        Category category = Category.builder()
                .name(name)
                .slug(slug)
                .description(request.getDescription())
                .build();

        return catalogMapper.toCategoryResponse(categoryRepository.save(category));
    }

    @Transactional
    @CacheEvict(value = CACHE_CATEGORIES, allEntries = true)
    public CategoryResponse updateCategory(Long id, CategoryRequest request) {
        Category category = categoryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found with ID: " + id));

        String name = request.getName().trim();
        String slug = resolveSlug(request.getSlug(), name);

        category.setName(name);
        category.setSlug(slug);
        category.setDescription(request.getDescription());

        return catalogMapper.toCategoryResponse(categoryRepository.save(category));
    }

    @Transactional
    @CacheEvict(value = CACHE_CATEGORIES, allEntries = true)
    public void deleteCategory(Long id) {
        if (!categoryRepository.existsById(id)) {
            throw new ResourceNotFoundException("Category not found with ID: " + id);
        }
        categoryRepository.deleteById(id);
    }

    private String resolveSlug(String requestedSlug, String name) {
        String raw = (requestedSlug != null && !requestedSlug.isBlank()) ? requestedSlug : name;
        return raw.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
    }
}
