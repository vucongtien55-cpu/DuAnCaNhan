package com.novamart.service;

import com.novamart.dto.response.CategoryResponse;

import java.util.List;

public interface CategoryService {

    // Lấy danh sách danh mục sản phẩm đang hoạt động
    List<CategoryResponse> getAllActiveCategories();

    // Lấy thông tin chi tiết danh mục theo slug
    CategoryResponse getCategoryBySlug(String slug);

    // Admin tạo danh mục sản phẩm mới (hỗ trợ danh mục cha - con)
    CategoryResponse createCategory(String name, String description, Long parentId);

    // Admin: mọi danh mục, kể cả đang ẩn
    List<CategoryResponse> getAllCategories();

    // Admin sửa danh mục (đường dẫn slug giữ nguyên để link cũ không hỏng)
    CategoryResponse updateCategory(Long id, String name, String description, Long parentId, boolean active);

    // Admin xóa danh mục không có sản phẩm và không có danh mục con
    void deleteCategory(Long id);
}
