package com.novamart.service.impl;

import com.novamart.dto.response.CategoryResponse;
import com.novamart.entity.Category;
import com.novamart.exception.BadRequestException;
import com.novamart.exception.ResourceNotFoundException;
import com.novamart.repository.CategoryRepository;
import com.novamart.service.CategoryService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
public class CategoryServiceImpl implements CategoryService {

    @Autowired
    private CategoryRepository categoryRepository;

    @Override
    public List<CategoryResponse> getAllActiveCategories() {
        return categoryRepository.findByActiveTrue().stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    @Override
    public CategoryResponse getCategoryBySlug(String slug) {
        Category category = categoryRepository.findBySlug(slug)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy danh mục sản phẩm"));
        return mapToResponse(category);
    }

    @Override
    @Transactional
    public CategoryResponse createCategory(String name, String description, Long parentId) {
        name = name == null ? "" : name.trim();
        if (name.isEmpty()) {
            throw new BadRequestException("Tên danh mục không được để trống");
        }
        com.novamart.dto.request.InputRules.requireMaxLength(name, 120, "Tên danh mục");
        com.novamart.dto.request.InputRules.requireMaxLength(description, 500, "Mô tả danh mục");

        String slug = generateSlug(name);
        // Tên chỉ gồm ký tự đặc biệt sẽ cho đường dẫn rỗng
        if (slug.replace("-", "").isEmpty()) {
            throw new BadRequestException("Tên danh mục phải có chữ hoặc số");
        }
        if (categoryRepository.existsBySlug(slug)) {
            throw new BadRequestException("Danh mục này đã tồn tại trên hệ thống!");
        }

        Category parent = null;
        if (parentId != null) {
            parent = categoryRepository.findById(parentId)
                    .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy danh mục cha"));
        }

        Category category = Category.builder()
                .name(name)
                .slug(slug)
                .description(description)
                .parent(parent)
                .active(true)
                .build();

        return mapToResponse(categoryRepository.save(category));
    }

    @Autowired
    private com.novamart.repository.ProductRepository productRepository;

    @Override
    public List<CategoryResponse> getAllCategories() {
        return categoryRepository.findAll().stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public CategoryResponse updateCategory(Long id, String name, String description, Long parentId, boolean active) {
        Category category = categoryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy danh mục"));
        name = name == null ? "" : name.trim();
        if (name.isEmpty()) {
            throw new BadRequestException("Tên danh mục không được để trống");
        }
        com.novamart.dto.request.InputRules.requireMaxLength(name, 120, "Tên danh mục");
        com.novamart.dto.request.InputRules.requireMaxLength(description, 500, "Mô tả danh mục");

        Category parent = null;
        if (parentId != null) {
            parent = categoryRepository.findById(parentId)
                    .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy danh mục cha"));
            // Không cho tạo vòng: cha mới không được là chính nó hoặc con cháu của nó
            for (Category step = parent; step != null; step = step.getParent()) {
                if (step.getId().equals(id)) {
                    throw new BadRequestException("Danh mục cha không hợp lệ!");
                }
            }
        }

        category.setName(name);
        category.setDescription(description);
        category.setParent(parent);
        category.setActive(active);
        return mapToResponse(categoryRepository.save(category));
    }

    @Override
    @Transactional
    public void deleteCategory(Long id) {
        Category category = categoryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy danh mục"));
        if (productRepository.existsByCategoryId(id) || !categoryRepository.findByParentId(id).isEmpty()) {
            throw new BadRequestException("Danh mục đang có sản phẩm hoặc danh mục con, hãy ẩn thay vì xóa!");
        }
        categoryRepository.delete(category);
    }

    private CategoryResponse mapToResponse(Category category) {
        return CategoryResponse.builder()
                .id(category.getId())
                .parentId(category.getParent() != null ? category.getParent().getId() : null)
                .parentName(category.getParent() != null ? category.getParent().getName() : null)
                .name(category.getName())
                .slug(category.getSlug())
                .description(category.getDescription())
                .active(category.isActive())
                .build();
    }

    private String generateSlug(String input) {
        if (input == null) return "";
        String normalized = input.replace("đ", "d").replace("Đ", "D");
        String nowhitespace = Pattern.compile("[\\s+]").matcher(normalized).replaceAll("-");
        String decomposed = Normalizer.normalize(nowhitespace, Normalizer.Form.NFD);
        String slug = Pattern.compile("[^\\w-]").matcher(decomposed).replaceAll("");
        return slug.toLowerCase(Locale.ENGLISH).replaceAll("-+", "-");
    }
}
