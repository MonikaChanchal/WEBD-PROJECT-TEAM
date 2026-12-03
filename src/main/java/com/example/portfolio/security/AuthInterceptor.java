package com.example.portfolio.security;

import com.example.portfolio.entity.Role;
import com.example.portfolio.entity.User;
import com.example.portfolio.exception.ApiException;
import com.example.portfolio.repository.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Optional;

/**
 * Roles: Visitor = no token (public endpoints only), Creator = own portfolios, Admin = everything.
 */
@Component
public class AuthInterceptor implements HandlerInterceptor {
    private final TokenService tokens;
    private final UserRepository users;

    public AuthInterceptor(TokenService tokens, UserRepository users) {
        this.tokens = tokens;
        this.users = users;
    }

    @Override
    public boolean preHandle(HttpServletRequest req, HttpServletResponse res, Object handler) {
        if ("OPTIONS".equals(req.getMethod())) return true;
        String path = req.getRequestURI();

        Optional<AuthUser> user = resolve(req, path);
        user.ifPresent(u -> req.setAttribute(AuthContext.ATTR, u));

        if (isPublic(path, req.getMethod())) return true;
        if (user.isEmpty()) throw ApiException.unauthorized("Sign in to continue");
        if (path.startsWith("/api/admin") && !user.get().isAdmin()) {
            throw ApiException.forbidden("Admin role required");
        }
        return true;
    }

    private boolean isPublic(String path, String method) {
        return path.startsWith("/api/public/")
                || path.equals("/api/auth/login")
                || path.equals("/api/auth/register")
                || (path.equals("/api/templates") && "GET".equals(method));
    }

    private Optional<AuthUser> resolve(HttpServletRequest req, String path) {
        String token = null;
        String h = req.getHeader("Authorization");
        if (h != null && h.startsWith("Bearer ")) {
            token = h.substring(7).trim();
        } else if (path.endsWith("/events")) {
            // EventSource cannot send headers, so SSE accepts the token as a query parameter.
            token = req.getParameter("access_token");
        }
        return tokens.verify(token)
                .flatMap(users::findById)
                .filter(User::isEnabled)
                .map(u -> new AuthUser(u.getId(), u.getUsername(), u.getRole() == null ? Role.CREATOR : u.getRole()));
    }
}
