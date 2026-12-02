package com.novamart.security;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.User;

import java.util.Collection;

/**
 * UserDetails của Spring Security kèm thêm phiên bản token,
 * dùng để so khớp với claim "ver" trong JWT.
 */
public class CustomUserDetails extends User {

    private final int tokenVersion;

    public CustomUserDetails(String username, String password, boolean enabled, boolean accountNonLocked,
                             Collection<? extends GrantedAuthority> authorities, int tokenVersion) {
        super(username, password, enabled, true, true, accountNonLocked, authorities);
        this.tokenVersion = tokenVersion;
    }

    public int getTokenVersion() {
        return tokenVersion;
    }
}
