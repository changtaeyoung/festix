package com.festix.festix.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Opaque, single-use refresh tokens kept in Redis ({@code auth:refresh:{sha256(token)} -> userId},
 * TTL = refresh lifetime). Redis TTL is the only expiry; there is no
 * Postgres copy.
 *
 * <p>Only the SHA-256 of the token is stored, so a Redis dump does not yield
 * usable tokens. The token itself is 256 bits from {@link SecureRandom}, so a
 * fast unsalted hash is sufficient (unlike a user-chosen password).
 *
 * <p>{@link #consume} uses GETDEL, so rotation is atomic: of two concurrent
 * refreshes with the same token exactly one wins.
 */
@Component
@RequiredArgsConstructor
public class RefreshTokenStore {

    private static final String PREFIX = "auth:refresh:";
    private static final int TOKEN_BYTES = 32;

    private final StringRedisTemplate redisTemplate;
    private final JwtProperties jwtProperties;
    private final SecureRandom secureRandom = new SecureRandom();

    public String issue(Long userId) {
        byte[] bytes = new byte[TOKEN_BYTES];
        secureRandom.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        redisTemplate.opsForValue().set(
                key(token), userId.toString(), Duration.ofDays(jwtProperties.refreshTokenExpirationDays()));
        return token;
    }

    /**
     * Atomically reads and deletes the token. Empty if it never existed,
     * expired, was already used, or was revoked by logout.
     */
    public Optional<Long> consume(String token) {
        String userId = redisTemplate.opsForValue().getAndDelete(key(token));
        return userId == null ? Optional.empty() : Optional.of(Long.parseLong(userId));
    }

    public void revoke(String token) {
        redisTemplate.delete(key(token));
    }

    private static String key(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return PREFIX + HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is guaranteed by every JVM", e);
        }
    }
}
