package com.assignment.chamnongdai.security;

import com.assignment.chamnongdai.service.IdentityService;
import java.util.List;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;

final class AccountPrincipal extends User {
    private final String credentialVersion;

    AccountPrincipal(String email, String encodedPassword, String role, boolean enabled) {
        super(email, encodedPassword, enabled, true, true, true, List.of(new SimpleGrantedAuthority("ROLE_" + role)));
        credentialVersion = IdentityService.digest(encodedPassword);
    }

    // The framework erases the encoded password after authentication. This stamp lets a concurrent reset
    // invalidate an authentication that checked the previous credential before opening its session.
    boolean current(String encodedPassword) {
        return credentialVersion.equals(IdentityService.digest(encodedPassword));
    }
}
