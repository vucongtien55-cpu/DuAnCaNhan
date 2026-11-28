package com.novamart.security;

import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.security.Key;
import java.util.Date;

@Component
public class JwtTokenProvider {

    @Value("${jwt.secret}")
    private String jwtSecret;

    @Value("${jwt.expiration}")
    private long jwtExpirationDate;

    // Lấy khóa bí mật HMAC-SHA để ký JWT Token
    private Key key() {
        return Keys.hmacShaKeyFor(jwtSecret.getBytes());
    }

    private static final String TOKEN_VERSION_CLAIM = "ver";

    // Tạo JWT Token dựa trên Email và phiên bản token hiện tại của người dùng
    public String generateToken(String email, int tokenVersion) {
        Date currentDate = new Date();
        Date expireDate = new Date(currentDate.getTime() + jwtExpirationDate);

        return Jwts.builder()
                .setSubject(email)
                .claim(TOKEN_VERSION_CLAIM, tokenVersion)
                .setIssuedAt(currentDate)
                .setExpiration(expireDate)
                .signWith(key(), SignatureAlgorithm.HS256)
                .compact();
    }

    // Trích xuất Email từ JWT Token
    public String getEmailFromJWT(String token) {
        Claims claims = Jwts.parserBuilder()
                .setSigningKey(key())
                .build()
                .parseClaimsJws(token)
                .getBody();
        return claims.getSubject();
    }

    // Trích xuất phiên bản token, trả về null nếu token không có claim này
    public Integer getTokenVersionFromJWT(String token) {
        Claims claims = Jwts.parserBuilder()
                .setSigningKey(key())
                .build()
                .parseClaimsJws(token)
                .getBody();
        return claims.get(TOKEN_VERSION_CLAIM, Integer.class);
    }

    // Kiểm tra tính hợp lệ và thời hạn của JWT Token
    public boolean validateToken(String token) {
        try {
            Jwts.parserBuilder().setSigningKey(key()).build().parseClaimsJws(token);
            return true;
        } catch (JwtException | IllegalArgumentException e) {
            return false;
        }
    }
}