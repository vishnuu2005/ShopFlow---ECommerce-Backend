package com.shopflow.dto.catalog;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class CategoryRequest {

    @NotBlank(message = "Category name is required")
    @Size(max = 120, message = "Category name must not exceed 120 characters")
    private String name;

    @Size(max = 140, message = "Slug must not exceed 140 characters")
    private String slug;

    @Size(max = 500, message = "Description must not exceed 500 characters")
    private String description;
}
