package com.novamart.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ReviewRequest {

    @Min(value = 1, message = "Vui lòng chọn từ 1 đến 5 sao")
    @Max(value = 5, message = "Vui lòng chọn từ 1 đến 5 sao")
    private int rating;

    @Size(max = 1000, message = "Nội dung đánh giá tối đa 1000 ký tự")
    private String comment;
}
