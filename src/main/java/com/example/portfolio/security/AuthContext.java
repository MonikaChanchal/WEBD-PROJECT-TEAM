package com.example.portfolio.security;

import com.example.portfolio.exception.ApiException;
import jakarta.servlet.http.HttpServletRequest;

public final class AuthContext {
    public static final String ATTR = "authUser";

    private AuthContext() {}

    public static AuthUser require(HttpServletRequest req) {
        Object o = req.getAttribute(ATTR);
        if (o instanceof AuthUser u) return u;
        throw ApiException.unauthorized("Authentication required");
    }

    public static AuthUser optional(HttpServletRequest req) {
        Object o = req.getAttribute(ATTR);
        return o instanceof AuthUser u ? u : null;
    }
}
