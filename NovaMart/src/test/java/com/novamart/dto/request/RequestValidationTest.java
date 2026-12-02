package com.novamart.dto.request;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class RequestValidationTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    private String invalidFields(Object request) {
        return validator.validate(request).stream()
                .map(violation -> violation.getPropertyPath().toString())
                .sorted()
                .collect(Collectors.joining(","));
    }

    @Test
    void shopPhoneAndLogoAreChecked() {
        ApplyShopRequest request = new ApplyShopRequest();
        request.setName("Shop");
        request.setContactPhone("abc");
        request.setLogoUrl("javascript:alert(1)");
        assertEquals("contactPhone,logoUrl", invalidFields(request));

        request.setContactPhone("0912 345-678");
        request.setLogoUrl("");
        assertEquals("", invalidFields(request));
        assertEquals("0912345678", request.getContactPhone());
    }

    @Test
    void addressPhoneAndLengthsAreChecked() {
        CreateAddressRequest request = new CreateAddressRequest();
        request.setRecipientName("A");
        request.setRecipientPhone("khong-phai-so");
        request.setProvince("HN");
        request.setDistrict("BD");
        request.setWard("CV");
        request.setDetail("x".repeat(300));

        assertEquals("detail,recipientPhone", invalidFields(request));
    }

    @Test
    void productPricesAndImageLinksAreChecked() {
        CreateProductRequest.VariantRequest variant = new CreateProductRequest.VariantRequest();
        variant.setSku("S1");
        variant.setVariantName("M");
        variant.setPrice(BigDecimal.TEN);
        variant.setCompareAtPrice(new BigDecimal("-5"));
        CreateProductRequest request = new CreateProductRequest();
        request.setCategoryId(1L);
        request.setName("SP");
        request.setImageUrls(List.of("javascript:alert(1)"));
        request.setVariants(List.of(variant));

        String fields = invalidFields(request);
        assertTrue(fields.contains("imageUrls[0]"), fields);
        assertTrue(fields.contains("variants[0].compareAtPrice"), fields);

        variant.setCompareAtPrice(null);
        request.setImageUrls(List.of("https://example.com/a.jpg", "/images/b.jpg"));
        assertEquals("", invalidFields(request));
    }
}
