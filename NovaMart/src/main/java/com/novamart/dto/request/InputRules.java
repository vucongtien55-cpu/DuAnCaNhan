package com.novamart.dto.request;

/**
 * Quy tắc kiểm tra dữ liệu dùng chung cho các request.
 */
public final class InputRules {

    public static final String PHONE = "^(0|\\+84)\\d{9,10}$";
    public static final String PHONE_MESSAGE = "Số điện thoại không hợp lệ (ví dụ: 0912345678)";

    // Link ảnh: http(s) hoặc đường dẫn nội bộ, không khoảng trắng. Chặn javascript:, data:...
    public static final String IMAGE_URL = "^(https?://|/(?!/))\\S+$";
    public static final String OPTIONAL_IMAGE_URL = "^$|^(https?://|/(?!/))\\S+$";
    public static final String IMAGE_URL_MESSAGE = "Link ảnh phải bắt đầu bằng http://, https:// hoặc /";

    private InputRules() {
    }

    // Cho các tham số trên URL (không đi qua @Valid): báo rõ ô nào quá dài thay vì lỗi database
    public static void requireMaxLength(String value, int max, String label) {
        if (value != null && value.length() > max) {
            throw new com.novamart.exception.BadRequestException(label + " tối đa " + max + " ký tự");
        }
    }

    // "0912 345-678" -> "0912345678"
    public static String compactPhone(String phone) {
        return phone == null ? null : phone.replaceAll("[\\s.-]", "");
    }
}
