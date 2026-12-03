package com.example.portfolio.web;

import com.example.portfolio.dto.Dtos.LoginRequest;
import com.example.portfolio.dto.Dtos.RegisterRequest;
import com.example.portfolio.entity.Role;
import com.example.portfolio.entity.User;
import com.example.portfolio.exception.ApiException;
import com.example.portfolio.repository.UserRepository;
import com.example.portfolio.security.AuthContext;
import com.example.portfolio.security.AuthUser;
import com.example.portfolio.security.TokenService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private static final Pattern USERNAME = Pattern.compile("^[A-Za-z0-9_-]{3,30}$");

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final TokenService tokens;

    public AuthController(UserRepository users, PasswordEncoder encoder, TokenService tokens) {
        this.users = users;
        this.encoder = encoder;
        this.tokens = tokens;
    }

    @PostMapping("/register")
    public ResponseEntity<Map<String, Object>> register(@RequestBody RegisterRequest req) {
        String username = req.username() == null ? "" : req.username().trim();
        if (!USERNAME.matcher(username).matches()) {
            throw ApiException.badRequest("Username must be 3-30 characters: letters, numbers, _ or -");
        }
        if (req.password() == null || req.password().length() < 6) {
            throw ApiException.badRequest("Password must be at least 6 characters");
        }
        String email = req.email() == null ? "" : req.email().trim();
        if (!email.isEmpty() && (!email.contains("@") || email.length() > 120)) {
            throw ApiException.badRequest("Enter a valid email address or leave it empty");
        }
        if (users.existsByUsernameIgnoreCase(username)) throw ApiException.conflict("That username is already taken");
        User u = new User();
        u.setUsername(username);
        u.setEmail(email.isEmpty() ? null : email);
        u.setPasswordHash(encoder.encode(req.password()));
        u.setRole(Role.CREATOR);
        users.save(u);
        return ResponseEntity.status(HttpStatus.CREATED).body(session(u));
    }

    @PostMapping("/login")
    public Map<String, Object> login(@RequestBody LoginRequest req) {
        User u = users.findByUsernameIgnoreCase(req.username() == null ? "" : req.username().trim())
                .filter(x -> req.password() != null && encoder.matches(req.password(), x.getPasswordHash()))
                .orElseThrow(() -> ApiException.unauthorized("Wrong username or password"));
        if (!u.isEnabled()) throw ApiException.forbidden("This account has been disabled");
        return session(u);
    }

    @GetMapping("/me")
    public Map<String, Object> me(HttpServletRequest req) {
        AuthUser u = AuthContext.require(req);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", u.id());
        m.put("username", u.username());
        m.put("role", u.role().name());
        return m;
    }

    private Map<String, Object> session(User u) {
        Map<String, Object> user = new LinkedHashMap<>();
        user.put("id", u.getId());
        user.put("username", u.getUsername());
        user.put("role", u.getRole().name());
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("token", tokens.create(u.getId()));
        m.put("user", user);
        return m;
    }
}
