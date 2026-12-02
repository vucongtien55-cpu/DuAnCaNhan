package com.novamart.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
//File đăng ký mở gian hàng
public class ApplyShopRequest {

    // Tên gian hàng muốn mở
    @NotBlank(message = "Tên gian hàng không được để trống")
    @Size(max = 150, message = "Tên gian hàng tối đa 150 ký tự")
    private String name;

    // Mô tả thông tin gian hàng
    @Size(max = 2000, message = "Mô tả gian hàng tối đa 2000 ký tự")
    private String description;

    // URL Logo gian hàng
    @Size(max = 500, message = "Link logo tối đa 500 ký tự")
    @Pattern(regexp = InputRules.OPTIONAL_IMAGE_URL, message = InputRules.IMAGE_URL_MESSAGE)
    private String logoUrl;

    // Số điện thoại hotline gian hàng
    @NotBlank(message = "Số điện thoại liên hệ không được để trống")
    @Pattern(regexp = InputRules.PHONE, message = InputRules.PHONE_MESSAGE)
    private String contactPhone;

    public void setContactPhone(String contactPhone) {
        this.contactPhone = InputRules.compactPhone(contactPhone);
    }
}
