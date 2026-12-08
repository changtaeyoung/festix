package com.festix.festix.security;

import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import javax.crypto.SecretKey;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Issues and parses self-signed HS256 access JWTs. Access tokens are short
 * lived and stateless (never looked up server-side); longevity comes from the
 * opaque refresh token in {@link RefreshTokenStore}.
 */
@Component
@RequiredArgsConstructor
public class JwtTokenProvider {

    private static final String CLAIM_CUSTOM_ID = "customId";

    private final JwtProperties jwtProperties;

    private SecretKey signingKey() {
        return Keys.hmacShaKeyFor(jwtProperties.secret().getBytes(StandardCharsets.UTF_8));
    }

    public String generateToken(Long userId, String customId) {
        Instant now = Instant.now();
        Instant expiry = now.plusSeconds(jwtProperties.accessTokenExpirationMinutes() * 60);
        return Jwts.builder()
                .subject(userId.toString())
                .claim(CLAIM_CUSTOM_ID, customId)
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiry))
                .signWith(signingKey())
                .compact();
    }

    /**
     * @throws JwtException if the token is malformed, expired, or fails
     *                       signature verification. Callers must not treat
     *                       this as a 500 — it means "not authenticated".
     */
    public UserPrincipal parse(String token) {
        var claims = Jwts.parser()
                .verifyWith(signingKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
        Long userId = Long.parseLong(claims.getSubject());
        String customId = claims.get(CLAIM_CUSTOM_ID, String.class);
        return new UserPrincipal(userId, customId);
    }
}
