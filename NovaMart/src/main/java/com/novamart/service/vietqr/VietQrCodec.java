package com.novamart.service.vietqr;

import com.novamart.exception.BadRequestException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Đọc và ghép chuỗi VietQR (chuẩn EMVCo + NAPAS).
 * Mỗi trường gồm: thẻ 2 chữ số, độ dài 2 chữ số, giá trị. Một số trường lại chứa các trường con,
 * nên luôn đọc theo thẻ và độ dài, không dựa vào vị trí cố định.
 */
public final class VietQrCodec {

    private static final String NAPAS_GUID = "A000000727";
    private static final Pattern BIN = Pattern.compile("\\d{6}");
    private static final Pattern ACCOUNT = Pattern.compile("[0-9A-Za-z]{4,19}");
    private static final Pattern CARD = Pattern.compile("\\d{16,19}");
    private static final Pattern AMOUNT = Pattern.compile("\\d{1,13}(\\.\\d{1,2})?");
    private static final int MAX_PAYLOAD = 512;

    private VietQrCodec() {
    }

    public static VietQrData parse(String payload) {
        if (payload == null || payload.length() < 8 || payload.length() > MAX_PAYLOAD) {
            throw invalid();
        }
        // Trường 63 (CRC) luôn đứng cuối: "6304" + 4 ký tự
        String body = payload.substring(0, payload.length() - 4);
        if (!body.endsWith("6304")
                || !Crc16.of(body).equalsIgnoreCase(payload.substring(payload.length() - 4))) {
            throw new BadRequestException("Mã QR bị lỗi (sai mã kiểm tra), vui lòng tải ảnh khác!");
        }

        Map<String, String> root = readFields(payload);
        if (!"01".equals(root.get("00"))) {
            throw invalid();
        }
        String initiation = root.getOrDefault("01", "11");
        if (!initiation.equals("11") && !initiation.equals("12")) {
            throw invalid();
        }

        String merchant = root.get("38");
        if (merchant == null) {
            throw notVietQr();
        }
        Map<String, String> account = readFields(merchant);
        if (!NAPAS_GUID.equals(account.get("00")) || account.get("01") == null) {
            throw notVietQr();
        }
        Map<String, String> beneficiary = readFields(account.get("01"));
        String bin = beneficiary.get("00");
        String number = beneficiary.get("01");
        String service = account.get("02");
        validateAccount(bin, number, service);

        if (!"704".equals(root.get("53")) || !"VN".equals(root.get("58"))) {
            throw new BadRequestException("Mã QR không dùng đồng Việt Nam!");
        }

        BigDecimal amount = null;
        if (root.containsKey("54")) {
            if (!AMOUNT.matcher(root.get("54")).matches()) {
                throw invalid();
            }
            amount = new BigDecimal(root.get("54"));
        }
        String content = root.containsKey("62") ? readFields(root.get("62")).get("08") : null;
        return new VietQrData(bin, number, service, "12".equals(initiation), amount, content);
    }

    // Ghép mã QR động cho một đơn hàng
    public static String build(String bin, String accountNumber, String serviceType, BigDecimal amount, String content) {
        validateAccount(bin, accountNumber, serviceType);
        if (amount == null || amount.signum() <= 0) {
            throw new BadRequestException("Số tiền chuyển khoản phải lớn hơn 0");
        }
        // VND không có phần lẻ
        String money = amount.setScale(0, RoundingMode.HALF_UP).toPlainString();
        if (money.length() > 13 || content == null || !content.matches("[0-9A-Za-z ]{1,25}")) {
            throw new BadRequestException("Số tiền hoặc nội dung chuyển khoản không hợp lệ");
        }

        String beneficiary = field("00", bin) + field("01", accountNumber);
        String payload = field("00", "01")
                + field("01", "12")
                + field("38", field("00", NAPAS_GUID) + field("01", beneficiary) + field("02", serviceType))
                + field("53", "704")
                + field("54", money)
                + field("58", "VN")
                + field("62", field("08", content))
                + "6304";
        return payload + Crc16.of(payload);
    }

    // Số tài khoản, thẻ và mã BIN phải đúng dạng trước khi lưu hoặc ghép mã
    public static void validateAccount(String bin, String accountNumber, String serviceType) {
        if (bin == null || !BIN.matcher(bin).matches()) {
            throw new BadRequestException("Mã ngân hàng không hợp lệ");
        }
        if (!VietQrData.TO_ACCOUNT.equals(serviceType) && !VietQrData.TO_CARD.equals(serviceType)) {
            throw new BadRequestException("Loại tài khoản không được hỗ trợ");
        }
        Pattern expected = VietQrData.TO_CARD.equals(serviceType) ? CARD : ACCOUNT;
        if (accountNumber == null || !expected.matcher(accountNumber).matches()) {
            throw new BadRequestException("Số tài khoản hoặc số thẻ không đúng định dạng");
        }
    }

    // Đọc một dãy trường liên tiếp; từ chối thẻ trùng, độ dài vượt chuỗi và ký tự thừa
    static Map<String, String> readFields(String data) {
        Map<String, String> fields = new LinkedHashMap<>();
        int position = 0;
        while (position < data.length()) {
            if (position + 4 > data.length()) {
                throw invalid();
            }
            String tag = data.substring(position, position + 2);
            String length = data.substring(position + 2, position + 4);
            if (!tag.matches("\\d{2}") || !length.matches("\\d{2}")) {
                throw invalid();
            }
            int end = position + 4 + Integer.parseInt(length);
            if (end > data.length() || fields.put(tag, data.substring(position + 4, end)) != null) {
                throw invalid();
            }
            position = end;
        }
        return fields;
    }

    private static String field(String tag, String value) {
        if (value.isEmpty() || value.length() > 99) {
            throw invalid();
        }
        return tag + String.format("%02d", value.length()) + value;
    }

    private static BadRequestException invalid() {
        return new BadRequestException("Mã QR không đúng cấu trúc VietQR!");
    }

    private static BadRequestException notVietQr() {
        return new BadRequestException("Đây không phải mã VietQR chuyển khoản ngân hàng (ví điện tử hoặc QR bán hàng không được hỗ trợ)!");
    }
}
