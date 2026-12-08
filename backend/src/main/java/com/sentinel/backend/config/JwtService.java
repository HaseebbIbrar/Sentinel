package com.sentinel.backend.config;

import com.sentinel.backend.domain.AppUser;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.util.Date;

/** Issues and checks the signed login tokens (HS256 JWT). */
@Service
public class JwtService {
    private final SecretKey key;
    private final long expiryMillis;

    public JwtService(@Value("${sentinel.jwt.secret}") String secretBase64,
                      @Value("${sentinel.jwt.expiry-hours:12}") long expiryHours) {
        this.key = Keys.hmacShaKeyFor(keyBytes(secretBase64));
        this.expiryMillis = expiryHours * 3600_000L;
    }

    /** A base64 secret of 32+ bytes is used as is; any other text is hashed to a 256-bit key. */
    private static byte[] keyBytes(String secret) {
        try {
            byte[] b = Decoders.BASE64.decode(secret.trim());
            if (b.length >= 32) return b;
        } catch (RuntimeException ignored) {
            // not base64: fall through
        }
        try {
            return java.security.MessageDigest.getInstance("SHA-256")
                    .digest(secret.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public String issue(AppUser user) {
        Date now = new Date();
        return Jwts.builder()
                .subject(String.valueOf(user.id))
                .claim("role", user.role.name())
                .issuedAt(now)
                .expiration(new Date(now.getTime() + expiryMillis))
                .signWith(key)
                .compact();
    }

    /** Returns the user id, or throws if the token is invalid or expired. */
    public long userId(String token) {
        Claims claims = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
        return Long.parseLong(claims.getSubject());
    }
}
