package com.novamart.service;

import com.novamart.exception.BadRequestException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ImageStorageServiceTest {

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 26, '\n', 0, 0};

    @TempDir
    Path directory;

    private MockMultipartFile file(String name, byte[] content) {
        return new MockMultipartFile("file", name, "image/png", content);
    }

    @Test
    void storesImageUnderARandomNameWithTheDetectedExtension() {
        ImageStorageService service = new ImageStorageService(directory.toString());

        String url = service.store(file("../../evil.exe", PNG));

        assertTrue(url.matches("/uploads/[0-9a-f]{32}\\.png"), url);
        assertTrue(Files.exists(directory.resolve(url.substring("/uploads/".length()))));
    }

    @Test
    void rejectsNonImagesEvenWhenNamedLikeOne() {
        ImageStorageService service = new ImageStorageService(directory.toString());

        assertThrows(BadRequestException.class, () -> service.store(file("a.png", "<svg onload=alert(1)>".getBytes())));
        assertThrows(BadRequestException.class, () -> service.store(file("a.png", new byte[0])));
        assertThrows(BadRequestException.class, () -> service.store(file("a.png", new byte[2 * 1024 * 1024 + 1])));
    }
}
