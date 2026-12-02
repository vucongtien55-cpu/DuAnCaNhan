package com.novamart.service.vietqr;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Danh sách ngân hàng nhận được chuyển khoản qua VietQR.
 * banks.json là bản chụp từ https://api.vietqr.io/v2/banks; cập nhật bằng cách tải lại và thay file.
 */
@Component
public class BankDirectory {

    public record Bank(String bin, String name, boolean transfer) {
    }

    private final Map<String, Bank> banks = new LinkedHashMap<>();

    public BankDirectory() {
        try (InputStream input = new ClassPathResource("banks.json").getInputStream()) {
            new ObjectMapper().readValue(input, new TypeReference<List<Bank>>() {
            }).stream().filter(Bank::transfer).forEach(bank -> banks.put(bank.bin(), bank));
        } catch (IOException e) {
            throw new UncheckedIOException("Không đọc được danh sách ngân hàng", e);
        }
    }

    public List<Bank> all() {
        return List.copyOf(banks.values());
    }

    public boolean supports(String bin) {
        return bin != null && banks.containsKey(bin);
    }

    public String nameOf(String bin) {
        Bank bank = banks.get(bin);
        return bank == null ? bin : bank.name();
    }
}
