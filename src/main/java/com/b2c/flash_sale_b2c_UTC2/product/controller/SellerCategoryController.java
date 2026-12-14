package com.b2c.flash_sale_b2c_UTC2.product.controller;

import com.b2c.flash_sale_b2c_UTC2.common.api.ApiResponse;
import com.b2c.flash_sale_b2c_UTC2.product.dto.CategoryResponse;
import com.b2c.flash_sale_b2c_UTC2.product.dto.CreateCategoryRequest;
import com.b2c.flash_sale_b2c_UTC2.product.service.CategoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import java.text.Normalizer;
import java.util.Locale;

@Tag(name = "Seller Categories", description = "Người bán tạo nhanh danh mục sản phẩm mới")
@RestController
@RequestMapping("/api/v1/seller/categories")
@RequiredArgsConstructor
public class SellerCategoryController {

    private final CategoryService categoryService;

    @Getter
    @Setter
    public static class SellerCreateCategoryRequest {
        @NotBlank(message = "Tên danh mục không được để trống")
        @Size(max = 100, message = "Tên danh mục tối đa 100 ký tự")
        private String name;

        @Size(max = 100, message = "Slug danh mục tối đa 100 ký tự")
        private String slug;

        @Size(max = 255, message = "Mô tả tối đa 255 ký tự")
        private String description;
    }

    @Operation(summary = "Người bán tạo nhanh danh mục mới", description = "Tự động tạo slug nếu chưa truyền và trả về danh mục mới (hoặc danh mục đã tồn tại nếu trùng tên/slug)")
    @PostMapping
    @PreAuthorize("hasAnyRole('SELLER', 'ADMIN')")
    public ResponseEntity<ApiResponse<CategoryResponse>> createCategory(
            @Valid @RequestBody SellerCreateCategoryRequest request
    ) {
        String trimmedName = request.getName().trim();
        String slug = (request.getSlug() != null && !request.getSlug().isBlank())
                ? toSlug(request.getSlug())
                : toSlug(trimmedName);

        // Nếu danh mục đã tồn tại theo tên hoặc slug, trả về danh mục hiện có để tránh lỗi khi nhập Excel hàng loạt
        for (CategoryResponse existing : categoryService.getAllCategories()) {
            if (existing.getName().equalsIgnoreCase(trimmedName) || existing.getSlug().equalsIgnoreCase(slug)) {
                return ResponseEntity.ok(ApiResponse.success("Danh mục đã tồn tại", existing));
            }
        }

        CreateCategoryRequest createRequest = CreateCategoryRequest.builder()
                .name(trimmedName)
                .slug(slug)
                .description(request.getDescription())
                .build();

        CategoryResponse created = categoryService.createCategory(createRequest);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Tạo mới danh mục thành công", created));
    }

    private static String toSlug(String input) {
        String normalized = Normalizer.normalize(input, Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "")
                .replace('đ', 'd')
                .replace('Đ', 'd')
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-|-$", "");
        return normalized.isBlank() ? "danh-muc-" + System.currentTimeMillis() : normalized;
    }
}
