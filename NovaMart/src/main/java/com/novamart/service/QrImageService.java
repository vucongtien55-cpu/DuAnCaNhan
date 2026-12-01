package com.novamart.service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.EncodeHintType;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.NotFoundException;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import com.novamart.exception.BadRequestException;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Base64;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/** Đọc chữ trong ảnh mã QR và vẽ mã QR mới. Ảnh tải lên chỉ được đọc rồi bỏ, không lưu. */
@Service
public class QrImageService {

    private static final long MAX_BYTES = 2 * 1024 * 1024;
    // Chặn ảnh nhỏ về dung lượng nhưng giải nén ra khổng lồ
    private static final int MAX_SIDE = 4096;
    private static final int OUTPUT_SIZE = 480;

    public String decode(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Vui lòng chọn một file ảnh");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new BadRequestException("Ảnh tối đa 2 MB");
        }
        try {
            return decode(file.getBytes());
        } catch (IOException e) {
            throw new UncheckedIOException("Không đọc được ảnh", e);
        }
    }

    public String decode(byte[] content) {
        BufferedImage image = readImage(content);
        // Ảnh PNG nền trong suốt phải đặt lên nền trắng, nếu không phần trong suốt thành đen
        BufferedImage flat = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = flat.createGraphics();
        graphics.setColor(Color.WHITE);
        graphics.fillRect(0, 0, flat.getWidth(), flat.getHeight());
        graphics.drawImage(image, 0, 0, null);
        graphics.dispose();

        BinaryBitmap bitmap = new BinaryBitmap(new HybridBinarizer(new BufferedImageLuminanceSource(flat)));
        try {
            return new MultiFormatReader().decode(bitmap, Map.of(
                    DecodeHintType.TRY_HARDER, Boolean.TRUE,
                    DecodeHintType.POSSIBLE_FORMATS, List.of(BarcodeFormat.QR_CODE),
                    DecodeHintType.CHARACTER_SET, "UTF-8")).getText();
        } catch (NotFoundException e) {
            throw new BadRequestException("Không tìm thấy mã QR trong ảnh. Hãy dùng ảnh rõ nét, đủ cả khung mã.");
        }
    }

    // Ảnh PNG dạng data URI để trang web hiển thị trực tiếp, không cần lưu file
    public String toDataUri(String payload) {
        try {
            BitMatrix matrix = new QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, OUTPUT_SIZE, OUTPUT_SIZE,
                    Map.of(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M, EncodeHintType.MARGIN, 4));
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            MatrixToImageWriter.writeToStream(matrix, "PNG", output);
            return "data:image/png;base64," + Base64.getEncoder().encodeToString(output.toByteArray());
        } catch (WriterException | IOException e) {
            throw new IllegalStateException("Không tạo được mã QR", e);
        }
    }

    private BufferedImage readImage(byte[] content) {
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(content))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw new BadRequestException("Chỉ nhận ảnh PNG hoặc JPEG");
            }
            ImageReader reader = readers.next();
            try {
                String format = reader.getFormatName().toLowerCase();
                if (!format.equals("png") && !format.equals("jpeg")) {
                    throw new BadRequestException("Chỉ nhận ảnh PNG hoặc JPEG");
                }
                reader.setInput(input);
                // Đọc kích thước trước khi giải nén cả ảnh
                if (reader.getWidth(0) > MAX_SIDE || reader.getHeight(0) > MAX_SIDE) {
                    throw new BadRequestException("Ảnh quá lớn, mỗi cạnh tối đa 4096 điểm ảnh");
                }
                return reader.read(0);
            } finally {
                reader.dispose();
            }
        } catch (IOException e) {
            throw new BadRequestException("Không đọc được ảnh, file có thể bị hỏng");
        }
    }
}
