package com.novamart.service.vietqr;

import com.novamart.service.QrImageService;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Đọc thử ảnh QR thật của nhiều ngân hàng.
 * Đặt ảnh PNG/JPEG vào testdata-local/qr/ (thư mục này không đưa lên git vì chứa số tài khoản thật).
 * Không có ảnh thì test được bỏ qua. Không in số tài khoản ra màn hình.
 */
class VietQrRealImageTest {

    @Test
    void everyRealQrImageCanBeReadAndRebuilt() throws IOException {
        Path folder = Path.of("testdata-local", "qr");
        assumeTrue(Files.isDirectory(folder), "Chưa có ảnh QR thật để thử");
        List<Path> files;
        try (Stream<Path> list = Files.list(folder)) {
            files = list.filter(p -> p.toString().toLowerCase().matches(".*\\.(png|jpe?g)")).toList();
        }
        assumeTrue(!files.isEmpty(), "Chưa có ảnh QR thật để thử");

        QrImageService images = new QrImageService();
        BankDirectory banks = new BankDirectory();
        for (Path file : files) {
            VietQrData data = VietQrCodec.parse(images.decode(Files.readAllBytes(file)));
            assertTrue(banks.supports(data.bankBin()), "Ngân hàng lạ trong file " + file.getFileName());
            VietQrCodec.validateAccount(data.bankBin(), data.accountNumber(), data.serviceType());
            System.out.println("Đọc được " + file.getFileName() + " - " + banks.nameOf(data.bankBin()));
        }
    }
}
