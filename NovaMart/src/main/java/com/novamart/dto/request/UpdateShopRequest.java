package com.novamart.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

// Tên gian hàng không đổi được ở đây vì gắn với đường dẫn và đã được kiểm duyệt
@Data
public class UpdateShopRequest {

    @Size(max = 2000, message = "Mô tả gian hàng tối đa 2000 ký tự")
    private String description;

    @Size(max = 500, message = "Link logo tối đa 500 ký tự")
    @Pattern(regexp = InputRules.OPTIONAL_IMAGE_URL, message = InputRules.IMAGE_URL_MESSAGE)
    private String logoUrl;

    @NotBlank(message = "Số điện thoại liên hệ không được để trống")
    @Pattern(regexp = InputRules.PHONE, message = InputRules.PHONE_MESSAGE)
    private String contactPhone;

    public void setContactPhone(String contactPhone) {
        this.contactPhone = InputRules.compactPhone(contactPhone);
    }
}
