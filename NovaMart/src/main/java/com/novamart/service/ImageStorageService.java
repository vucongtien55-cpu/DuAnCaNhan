package com.novamart.service;

import com.novamart.exception.BadRequestException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.UUID;

/**
 * Lưu ảnh người bán tải lên vào thư mục trên máy chủ.
 * Loại file được xác định từ nội dung, không tin tên file hay Content-Type do trình duyệt gửi.
 */
@Service
public class ImageStorageService {

    private static final long MAX_BYTES = 2 * 1024 * 1024;

    private final Path directory;

    public ImageStorageService(@Value("${app.upload.dir:uploads}") String directory) {
        this.directory = Path.of(directory).toAbsolutePath().normalize();
        try {
            Files.createDirectories(this.directory);
        } catch (IOException e) {
            throw new UncheckedIOException("Không tạo được thư mục lưu ảnh", e);
        }
    }

    public Path getDirectory() {
        return directory;
    }

    // Trả về đường dẫn công khai của ảnh, ví dụ /uploads/ab12....png
    public String store(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Vui lòng chọn một file ảnh");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new BadRequestException("Ảnh tối đa 2 MB");
        }
        try {
            byte[] content = file.getBytes();
            // Tên file ngẫu nhiên: không dùng tên gốc nên không thể ghi ra ngoài thư mục
            String name = UUID.randomUUID().toString().replace("-", "") + "." + detectExtension(content);
            Files.write(directory.resolve(name), content);
            return "/uploads/" + name;
        } catch (IOException e) {
            throw new UncheckedIOException("Không lưu được ảnh", e);
        }
    }

    // Chỉ nhận JPEG, PNG, GIF, WEBP. SVG bị loại vì có thể chứa mã script
    private String detectExtension(byte[] data) {
        if (startsWith(data, 0, new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF})) return "jpg";
        if (startsWith(data, 0, new byte[]{(byte) 0x89, 'P', 'N', 'G', '\r', '\n'})) return "png";
        if (startsWith(data, 0, "GIF87a".getBytes(StandardCharsets.US_ASCII))
                || startsWith(data, 0, "GIF89a".getBytes(StandardCharsets.US_ASCII))) return "gif";
        if (startsWith(data, 0, "RIFF".getBytes(StandardCharsets.US_ASCII))
                && startsWith(data, 8, "WEBP".getBytes(StandardCharsets.US_ASCII))) return "webp";
        throw new BadRequestException("Chỉ nhận ảnh JPEG, PNG, GIF hoặc WEBP");
    }

    private boolean startsWith(byte[] data, int offset, byte[] prefix) {
        return data.length >= offset + prefix.length
                && Arrays.equals(data, offset, offset + prefix.length, prefix, 0, prefix.length);
    }
}
