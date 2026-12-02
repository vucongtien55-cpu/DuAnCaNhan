package com.novamart.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
//file tạo địa chỉ mới
public class CreateAddressRequest {

    // Tên người nhận hàng
    @NotBlank(message = "Tên người nhận không được để trống")
    @Size(max = 150, message = "Tên người nhận tối đa 150 ký tự")
    private String recipientName;

    // Số điện thoại người nhận
    @NotBlank(message = "Số điện thoại nhận không được để trống")
    @Pattern(regexp = InputRules.PHONE, message = InputRules.PHONE_MESSAGE)
    private String recipientPhone;

    // Tỉnh / Thành phố
    @NotBlank(message = "Tỉnh/Thành phố không được để trống")
    @Size(max = 100, message = "Tỉnh/Thành phố tối đa 100 ký tự")
    private String province;

    // Quận / Huyện
    @NotBlank(message = "Quận/Huyện không được để trống")
    @Size(max = 100, message = "Quận/Huyện tối đa 100 ký tự")
    private String district;

    // Phường / Xã
    @NotBlank(message = "Phường/Xã không được để trống")
    @Size(max = 100, message = "Phường/Xã tối đa 100 ký tự")
    private String ward;

    // Địa chỉ chi tiết (số nhà, tên đường...)
    @NotBlank(message = "Địa chỉ chi tiết không được để trống")
    @Size(max = 255, message = "Địa chỉ chi tiết tối đa 255 ký tự")
    private String detail;

    // Đặt làm địa chỉ mặc định hay không
    private boolean isDefault = false;

    public void setRecipientPhone(String recipientPhone) {
        this.recipientPhone = InputRules.compactPhone(recipientPhone);
    }
}
