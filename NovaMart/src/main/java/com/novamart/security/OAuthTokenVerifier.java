package com.novamart.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.novamart.exception.BadRequestException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Xác minh token OAuth2 trực tiếp với Google/Facebook rồi trả về thông tin người dùng đáng tin cậy.
 */
@Component
public class OAuthTokenVerifier {

    public record OAuthUserInfo(String provider, String providerId, String email, String fullName, String avatarUrl) {
    }

    @Value("${oauth.google.client-id:}")
    private String googleClientId;

    @Value("${oauth.facebook.app-id:}")
    private String facebookAppId;

    @Value("${oauth.facebook.app-secret:}")
    private String facebookAppSecret;

    private final RestTemplate restTemplate = new RestTemplate();

    public OAuthUserInfo verify(String provider, String token) {
        String p = provider == null ? "" : provider.toLowerCase().trim();
        try {
            return switch (p) {
                case "google" -> verifyGoogle(token);
                case "facebook" -> verifyFacebook(token);
                default -> throw new BadRequestException("Nhà cung cấp đăng nhập không được hỗ trợ: " + provider);
            };
        } catch (RestClientException e) {
            throw new BadRequestException("Token đăng nhập không hợp lệ hoặc đã hết hạn!");
        }
    }

    private OAuthUserInfo verifyGoogle(String idToken) {
        if (googleClientId.isBlank()) {
            throw new BadRequestException("Đăng nhập Google chưa được cấu hình trên máy chủ!");
        }
        JsonNode body = restTemplate.getForObject(
                UriComponentsBuilder.fromUriString("https://oauth2.googleapis.com/tokeninfo")
                        .queryParam("id_token", idToken).build().toUri(),
                JsonNode.class);

        // Token phải được cấp cho đúng ứng dụng của ta và email phải được Google xác minh
        if (body == null
                || !googleClientId.equals(body.path("aud").asText())
                || !"true".equalsIgnoreCase(body.path("email_verified").asText())
                || body.path("email").asText("").isBlank()) {
            throw new BadRequestException("Token Google không hợp lệ!");
        }
        return new OAuthUserInfo("google",
                body.path("sub").asText(),
                body.path("email").asText(),
                body.path("name").asText(null),
                body.path("picture").asText(null));
    }

    private OAuthUserInfo verifyFacebook(String accessToken) {
        if (facebookAppId.isBlank() || facebookAppSecret.isBlank()) {
            throw new BadRequestException("Đăng nhập Facebook chưa được cấu hình trên máy chủ!");
        }
        // Kiểm tra token được cấp cho đúng ứng dụng của ta
        JsonNode debug = restTemplate.getForObject(
                UriComponentsBuilder.fromUriString("https://graph.facebook.com/debug_token")
                        .queryParam("input_token", accessToken)
                        .queryParam("access_token", facebookAppId + "|" + facebookAppSecret)
                        .build().toUri(),
                JsonNode.class);
        JsonNode data = debug == null ? null : debug.path("data");
        if (data == null || !data.path("is_valid").asBoolean(false)
                || !facebookAppId.equals(data.path("app_id").asText())) {
            throw new BadRequestException("Token Facebook không hợp lệ!");
        }

        JsonNode me = restTemplate.getForObject(
                UriComponentsBuilder.fromUriString("https://graph.facebook.com/me")
                        .queryParam("fields", "id,name,email,picture")
                        .queryParam("access_token", accessToken)
                        .build().toUri(),
                JsonNode.class);
        if (me == null || me.path("id").asText("").isBlank()) {
            throw new BadRequestException("Token Facebook không hợp lệ!");
        }
        if (me.path("email").asText("").isBlank()) {
            throw new BadRequestException("Tài khoản Facebook không cung cấp email, không thể đăng nhập!");
        }
        return new OAuthUserInfo("facebook",
                me.path("id").asText(),
                me.path("email").asText(),
                me.path("name").asText(null),
                me.path("picture").path("data").path("url").asText(null));
    }
}
