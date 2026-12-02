package com.novamart;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

/**
 * Test tích hợp chạy trên PostgreSQL thật, qua đủ các lớp: bảo mật, service, database, migration.
 * Chỉ chạy khi đặt TEST_DB_URL trỏ tới một database riêng cho test (tên phải chứa "test"):
 *   TEST_DB_URL=jdbc:postgresql://localhost:5432/novamart_test TEST_DB_PASSWORD=... ./gradlew test
 */
@SpringBootTest
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "TEST_DB_URL", matches = ".*test.*")
class NovaMartApplicationTests {

    // Sinh một lần: supplier của DynamicPropertySource được gọi lại mỗi lần đọc cấu hình
    private static final String ADMIN_EMAIL = UUID.randomUUID().toString().substring(0, 8) + "-admin@integration.test";
    private static final String JWT_SECRET = UUID.randomUUID().toString() + UUID.randomUUID();
    private static final String PASSWORD = "Test" + UUID.randomUUID().toString().substring(0, 8) + "1";
    private static final String ADMIN_PASSWORD = "Admin" + UUID.randomUUID().toString().substring(0, 8) + "1";

    @DynamicPropertySource
    static void testProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("TEST_DB_URL"));
        registry.add("spring.datasource.username", () -> System.getenv().getOrDefault("TEST_DB_USERNAME", "postgres"));
        registry.add("spring.datasource.password", () -> System.getenv("TEST_DB_PASSWORD"));
        registry.add("spring.jpa.show-sql", () -> "false");
        registry.add("jwt.secret", () -> JWT_SECRET);
        // Email admin riêng cho mỗi lần chạy để luôn biết mật khẩu của nó
        registry.add("app.admin.email", () -> ADMIN_EMAIL);
        registry.add("app.admin.password", () -> ADMIN_PASSWORD);
        registry.add("app.upload.dir", () -> "build/test-uploads");
        // Không phụ thuộc cấu hình trong .env của máy đang chạy test
        registry.add("app.registration.require-verification", () -> "false");
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    private String admin;
    private String seller;
    private long variantId;
    private int run;

    private JsonNode call(MockHttpServletRequestBuilder request, String token, Object body, int expectedStatus) throws Exception {
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(body));
        }
        var response = mvc.perform(request).andReturn().getResponse();
        String text = response.getContentAsString(StandardCharsets.UTF_8);
        assertEquals(expectedStatus, response.getStatus(), text);
        return json.readTree(text).path("data");
    }

    private int status(MockHttpServletRequestBuilder request, String token, Object body) throws Exception {
        request.header("Authorization", "Bearer " + token);
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(body));
        }
        return mvc.perform(request).andReturn().getResponse().getStatus();
    }

    private String login(String email, String password) throws Exception {
        return call(post("/api/v1/auth/login"), null, Map.of("email", email, "password", password), 200)
                .path("accessToken").asText();
    }

    private String newUser() throws Exception {
        String email = UUID.randomUUID().toString().substring(0, 12) + "@integration.test";
        call(post("/api/v1/auth/register"), null,
                Map.of("email", email, "password", PASSWORD, "fullName", "Test", "phone", ""), 200);
        return login(email, PASSWORD);
    }

    private Map<String, Object> checkoutBody(String buyer) throws Exception {
        long addressId = call(post("/api/v1/addresses"), buyer, Map.of(
                "recipientName", "A", "recipientPhone", "0912345678", "province", "HN",
                "district", "BD", "ward", "CV", "detail", "1"), 200).path("id").asLong();
        return Map.of("addressId", addressId, "paymentMethod", "COD");
    }

    private void addToCart(String buyer, int quantity) throws Exception {
        call(post("/api/v1/cart/items"), buyer, Map.of("variantId", variantId, "quantity", quantity), 200);
    }

    private void assertStock(int available, int reserved) throws Exception {
        JsonNode stock = call(get("/api/v1/seller/inventory/variants/" + variantId), seller, null, 200);
        assertEquals(available, stock.path("quantityAvailable").asInt(), "available");
        assertEquals(reserved, stock.path("quantityReserved").asInt(), "reserved");
    }

    @BeforeEach
    void shopWithFiveItems() throws Exception {
        admin = login(ADMIN_EMAIL, ADMIN_PASSWORD);
        seller = newUser();
        String unique = UUID.randomUUID().toString().substring(0, 8);
        long shopId = call(post("/api/v1/shops/apply"), seller,
                Map.of("name", "Shop " + unique, "contactPhone", "0912345678"), 200).path("id").asLong();
        call(patch("/api/v1/admin/shops/" + shopId + "/approve"), admin, null, 200);
        long categoryId = call(get("/api/v1/categories"), null, null, 200).get(0).path("id").asLong();
        variantId = call(post("/api/v1/seller/products"), seller, Map.of(
                "categoryId", categoryId, "name", "SP " + unique,
                "variants", List.of(Map.of("sku", "IT-" + unique, "variantName", "M", "price", 100000, "initialStock", 5))), 200)
                .path("variants").get(0).path("id").asLong();
    }

    @Test
    void stockFollowsTheOrderFromCheckoutToDeliveryAndCancellation() throws Exception {
        String buyer = newUser();
        Map<String, Object> checkout = checkoutBody(buyer);

        addToCart(buyer, 2);
        JsonNode order = call(post("/api/v1/orders/checkout"), buyer, checkout, 200);
        assertStock(3, 2);

        long shopOrder = order.path("shopOrders").get(0).path("shopOrderId").asLong();
        for (String next : List.of("CONFIRMED", "PROCESSING", "SHIPPING", "DELIVERED")) {
            call(patch("/api/v1/seller/shop-orders/" + shopOrder + "/status").param("status", next), seller, null, 200);
        }
        assertStock(3, 0);

        addToCart(buyer, 3);
        long second = call(post("/api/v1/orders/checkout"), buyer, checkout, 200).path("orderId").asLong();
        assertStock(0, 3);
        call(post("/api/v1/orders/" + second + "/cancel"), buyer, null, 200);
        assertStock(3, 0);
    }

    @Test
    void doubleCheckoutCreatesOnlyOneOrder() throws Exception {
        String buyer = newUser();
        Map<String, Object> checkout = checkoutBody(buyer);
        addToCart(buyer, 1);

        List<Integer> results = together(
                () -> status(post("/api/v1/orders/checkout"), buyer, checkout),
                () -> status(post("/api/v1/orders/checkout"), buyer, checkout));

        assertEquals(1, results.stream().filter(code -> code == 200).count(), results.toString());
        assertStock(4, 1);
    }

    @Test
    void twoBuyersCannotBothTakeTheLastItems() throws Exception {
        String first = newUser();
        String second = newUser();
        Map<String, Object> firstCheckout = checkoutBody(first);
        Map<String, Object> secondCheckout = checkoutBody(second);
        addToCart(first, 5);
        addToCart(second, 5);

        List<Integer> results = together(
                () -> status(post("/api/v1/orders/checkout"), first, firstCheckout),
                () -> status(post("/api/v1/orders/checkout"), second, secondCheckout));

        assertEquals(1, results.stream().filter(code -> code == 200).count(), results.toString());
        assertStock(0, 5);
    }

    @Test
    void protectedAreasStayClosed() throws Exception {
        String buyer = newUser();

        call(get("/api/v1/orders"), null, null, 401);
        call(get("/api/v1/admin/users"), buyer, null, 403);
        call(get("/api/v1/seller/products"), buyer, null, 403);
        call(get("/api/v1/seller/inventory/variants/" + variantId), buyer, null, 403);
    }

    private List<Integer> together(Callable<Integer> a, Callable<Integer> b) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            var results = pool.invokeAll(List.of(a, b));
            return List.of(results.get(0).get(), results.get(1).get());
        } finally {
            pool.shutdown();
        }
    }
}
