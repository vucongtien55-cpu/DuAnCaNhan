package com.novamart.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
//File tạo sản phẩm và biến thể
public class CreateProductRequest {

    // ID danh mục chứa sản phẩm
    @NotNull(message = "Vui lòng chọn danh mục sản phẩm")
    private Long categoryId;

    // Tên sản phẩm
    @NotBlank(message = "Tên sản phẩm không được để trống")
    @Size(max = 200, message = "Tên sản phẩm tối đa 200 ký tự")
    private String name;

    // Mô tả chi tiết sản phẩm
    @Size(max = 5000, message = "Mô tả sản phẩm tối đa 5000 ký tự")
    private String description;

    // Danh sách URL ảnh sản phẩm
    @Size(max = 10, message = "Tối đa 10 ảnh cho một sản phẩm")
    private List<@NotBlank(message = "Link ảnh không được để trống")
            @Size(max = 500, message = "Link ảnh tối đa 500 ký tự")
            @Pattern(regexp = InputRules.IMAGE_URL, message = InputRules.IMAGE_URL_MESSAGE) String> imageUrls;

    // Danh sách biến thể của sản phẩm (màu sắc, kích thước...)
    @NotEmpty(message = "Sản phẩm phải có ít nhất 1 biến thể")
    @Valid
    private List<VariantRequest> variants;

    @Data
    public static class VariantRequest {
        // Chỉ dùng khi sửa sản phẩm: ID biến thể đã có; để trống là biến thể mới
        private Long id;

        // Mã SKU độc nhất của biến thể
        @NotBlank(message = "Mã SKU không được để trống")
        @Size(max = 80, message = "Mã SKU tối đa 80 ký tự")
        private String sku;

        // Tên biến thể (Ví dụ: Đen - 128GB)
        @NotBlank(message = "Tên biến thể không được để trống")
        @Size(max = 150, message = "Tên biến thể tối đa 150 ký tự")
        private String variantName;

        // Ảnh riêng của phân loại (không bắt buộc)
        @Size(max = 500, message = "Link ảnh tối đa 500 ký tự")
        @Pattern(regexp = InputRules.OPTIONAL_IMAGE_URL, message = InputRules.IMAGE_URL_MESSAGE)
        private String imageUrl;

        // Giá bán thực tế (bắt buộc > 0)
        @NotNull(message = "Giá bán không được để trống")
        @Min(value = 1, message = "Giá bán phải lớn hơn 0")
        @Digits(integer = 15, fraction = 2, message = "Giá bán quá lớn hoặc có quá nhiều số lẻ")
        private BigDecimal price;

        // Giá niêm yết (gốc) nếu có
        @DecimalMin(value = "0", inclusive = false, message = "Giá niêm yết phải lớn hơn 0")
        @Digits(integer = 15, fraction = 2, message = "Giá niêm yết quá lớn hoặc có quá nhiều số lẻ")
        private BigDecimal compareAtPrice;

        // Số lượng tồn kho khởi tạo
        @Min(value = 0, message = "Số lượng kho không được âm")
        private int initialStock = 0;
    }
}
