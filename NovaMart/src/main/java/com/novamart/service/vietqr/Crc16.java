package com.novamart.service.vietqr;

import java.nio.charset.StandardCharsets;

/**
 * CRC-16/CCITT-FALSE: đa thức 0x1021, khởi tạo 0xFFFF, không đảo bit, không XOR cuối.
 * CRC chỉ phát hiện chuỗi bị hỏng khi truyền, không nói gì về chủ tài khoản.
 */
public final class Crc16 {

    private Crc16() {
    }

    // Kết quả là 4 ký tự hex viết hoa, đúng dạng ghi trong trường 63 của mã QR
    public static String of(String text) {
        int crc = 0xFFFF;
        for (byte b : text.getBytes(StandardCharsets.UTF_8)) {
            crc ^= (b & 0xFF) << 8;
            for (int bit = 0; bit < 8; bit++) {
                crc = (crc & 0x8000) != 0 ? (crc << 1) ^ 0x1021 : crc << 1;
                crc &= 0xFFFF;
            }
        }
        return String.format("%04X", crc);
    }
}
