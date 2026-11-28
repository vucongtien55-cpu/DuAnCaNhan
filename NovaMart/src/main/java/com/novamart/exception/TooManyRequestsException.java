package com.novamart.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * Ngoại lệ ném ra khi client gửi quá nhiều request trong thời gian ngắn (ví dụ: đăng nhập sai liên tục).
 * Trả về HTTP Status 429 TOO MANY REQUESTS.
 */
@ResponseStatus(HttpStatus.TOO_MANY_REQUESTS)
public class TooManyRequestsException extends RuntimeException {

    public TooManyRequestsException(String message) {
        super(message);
    }
}
