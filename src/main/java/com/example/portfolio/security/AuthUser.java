package com.example.portfolio.security;

import com.example.portfolio.entity.Role;

public record AuthUser(Long id, String username, Role role) {
    public boolean isAdmin() {
        return role == Role.ADMIN;
    }
}
