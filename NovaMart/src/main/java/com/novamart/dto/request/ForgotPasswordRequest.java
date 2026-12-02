package com.novamart.dto.request;

<<<<<<< HEAD
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
=======
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
>>>>>>> 02a60526ee36756cf5a9221bdf2dc09bfeac08d1
import lombok.Data;

@Data
public class ForgotPasswordRequest {

<<<<<<< HEAD
    @NotBlank(message = "Email không được để trống")
    @Email(message = "Email không hợp lệ")
    private String email;
}

=======
    @NotNull(message = "Vui lòng chọn cách xác minh")
    private ResetChannel channel;

    @NotBlank(message = "Vui lòng nhập email hoặc số điện thoại")
    @Size(max = 255, message = "Thông tin nhập vào quá dài")
    private String identifier;
}
>>>>>>> 02a60526ee36756cf5a9221bdf2dc09bfeac08d1
