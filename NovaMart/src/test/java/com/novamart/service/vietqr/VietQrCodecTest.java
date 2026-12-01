package com.novamart.service.vietqr;

import com.novamart.exception.BadRequestException;
import com.novamart.service.QrImageService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.math.BigDecimal;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

// Toàn bộ số tài khoản ở đây là dữ liệu giả
class VietQrCodecTest {

    private final QrImageService images = new QrImageService();

    private static String withCrc(String body) {
        return body + "6304" + Crc16.of(body + "6304");
    }

    private static String field(String tag, String value) {
        return tag + String.format("%02d", value.length()) + value;
    }

    @Test
    void crcMatchesTheStandardCheckValue() {
        assertEquals("29B1", Crc16.of("123456789"));
    }

    @Test
    void builtPayloadReadsBackFieldByField() {
        String payload = VietQrCodec.build("970422", "0000000001", VietQrData.TO_ACCOUNT, new BigDecimal("130000.00"), "NMABC123XYZ");

        VietQrData data = VietQrCodec.parse(payload);

        assertEquals("970422", data.bankBin());
        assertEquals("0000000001", data.accountNumber());
        assertEquals(VietQrData.TO_ACCOUNT, data.serviceType());
        assertTrue(data.dynamic());
        assertEquals(new BigDecimal("130000"), data.amount());
        assertEquals("NMABC123XYZ", data.content());
        assertTrue(payload.startsWith("000201010212"));
    }

    @Test
    void fieldOrderDoesNotMatter() {
        String account = field("02", "QRIBFTTA") + field("01", field("01", "0000000001") + field("00", "970436"))
                + field("00", "A000000727");
        String body = field("00", "01") + field("58", "VN") + field("59", "TEN GIA") + field("38", account) + field("53", "704");

        VietQrData data = VietQrCodec.parse(withCrc(body));

        assertEquals("970436", data.bankBin());
        assertEquals("0000000001", data.accountNumber());
        assertFalse(data.dynamic());
        assertNull(data.amount());
    }

    @Test
    void changingOneCharacterBreaksTheChecksum() {
        String payload = VietQrCodec.build("970422", "0000000001", VietQrData.TO_ACCOUNT, BigDecimal.TEN, "NM1");
        String tampered = payload.replace("0000000001", "0000000002");

        assertThrows(BadRequestException.class, () -> VietQrCodec.parse(tampered));
    }

    @Test
    void rejectsWalletsOtherCurrenciesAndBrokenLengths() {
        String wallet = field("00", "01") + field("38", field("00", "A000000775") + field("01", "x")) + field("53", "704") + field("58", "VN");
        String account = field("00", "A000000727") + field("01", field("00", "970422") + field("01", "0000000001")) + field("02", "QRIBFTTA");
        String dollars = field("00", "01") + field("38", account) + field("53", "840") + field("58", "VN");
        String overrun = field("00", "01") + "3899" + "abc";
        String duplicate = field("00", "01") + field("00", "01") + field("38", account) + field("53", "704") + field("58", "VN");

        for (String body : new String[]{wallet, dollars, overrun, duplicate}) {
            assertThrows(BadRequestException.class, () -> VietQrCodec.parse(withCrc(body)), body);
        }
        assertThrows(BadRequestException.class, () -> VietQrCodec.parse("https://example.com"));
        assertThrows(BadRequestException.class, () -> VietQrCodec.parse(null));
    }

    @Test
    void validatesBankCodeAccountAndCard() {
        assertThrows(BadRequestException.class, () -> VietQrCodec.validateAccount("97042", "0000000001", "QRIBFTTA"));
        assertThrows(BadRequestException.class, () -> VietQrCodec.validateAccount("970422", "12 34", "QRIBFTTA"));
        assertThrows(BadRequestException.class, () -> VietQrCodec.validateAccount("970422", "0000000001", "QRIBFTTC"));
        assertThrows(BadRequestException.class, () -> VietQrCodec.validateAccount("970422", "0000000001", "KHAC"));
        VietQrCodec.validateAccount("970422", "9704000000000018", "QRIBFTTC");
    }

    @Test
    void drawnImageDecodesToTheSamePayloadForEveryShop() {
        String first = VietQrCodec.build("970422", "0000000001", VietQrData.TO_ACCOUNT, new BigDecimal("130000"), "NMAAAA");
        String second = VietQrCodec.build("970436", "0000000002", VietQrData.TO_ACCOUNT, new BigDecimal("230000"), "NMBBBB");

        for (String payload : new String[]{first, second}) {
            byte[] png = Base64.getDecoder().decode(images.toDataUri(payload).split(",")[1]);
            assertEquals(payload, images.decode(new MockMultipartFile("file", "qr.png", "image/png", png)));
        }
        assertNotEquals(VietQrCodec.parse(first).amount(), VietQrCodec.parse(second).amount());
    }

    @Test
    void rejectsFilesThatAreNotQrImages() {
        assertThrows(BadRequestException.class,
                () -> images.decode(new MockMultipartFile("file", "a.png", "image/png", "khong phai anh".getBytes())));
        assertThrows(BadRequestException.class,
                () -> images.decode(new MockMultipartFile("file", "a.png", "image/png", new byte[0])));
    }

    @Test
    void bankDirectoryKnowsCommonBanks() {
        BankDirectory banks = new BankDirectory();

        assertTrue(banks.supports("970422"));
        assertTrue(banks.supports("970436"));
        assertFalse(banks.supports("000000"));
    }
}
