package com.example.portfolio.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;

/**
 * Minimal stateless signed token: base64url("userId.expiryEpochSeconds") + "." + HMAC-SHA256.
 * Keeps the project free of a full Spring Security setup while still being tamper-proof.
 */
@Service
public class TokenService {
    private final byte[] secret;
    private final long ttlSeconds;

    public TokenService(@Value("${app.auth.secret}") String secret,
                        @Value("${app.auth.token-hours:24}") long hours) {
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
        this.ttlSeconds = hours * 3600;
    }

    public String create(long userId) {
        String payload = userId + "." + (Instant.now().getEpochSecond() + ttlSeconds);
        return b64(payload.getBytes(StandardCharsets.UTF_8)) + "." + sign(payload);
    }

    public Optional<Long> verify(String token) {
        try {
            if (token == null) return Optional.empty();
            String[] parts = token.split("\\.");
            if (parts.length != 2) return Optional.empty();
            String payload = new String(Base64.getUrlDecoder().decode(parts[0]), StandardCharsets.UTF_8);
            String expected = sign(payload);
            if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                    parts[1].getBytes(StandardCharsets.UTF_8))) {
                return Optional.empty();
            }
            String[] p = payload.split("\\.");
            long exp = Long.parseLong(p[1]);
            if (exp < Instant.now().getEpochSecond()) return Optional.empty();
            return Optional.of(Long.parseLong(p[0]));
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    private String sign(String payload) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return b64(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String b64(byte[] b) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }
}
