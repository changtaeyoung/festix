package com.festix.festix.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;

class JwtTokenProviderTest {

    private static final String SECRET = "test-secret-key-at-least-32-bytes-long-for-hs256";

    @Test
    void tokenRoundTripsBackToTheSamePrincipal() {
        JwtTokenProvider provider = new JwtTokenProvider(new JwtProperties(SECRET, 30, 7));

        String token = provider.generateToken(42L, "alice");
        UserPrincipal principal = provider.parse(token);

        assertThat(principal.userId()).isEqualTo(42L);
        assertThat(principal.customId()).isEqualTo("alice");
    }

    @Test
    void expiredTokenFailsToParse() throws InterruptedException {
        JwtTokenProvider provider = new JwtTokenProvider(new JwtProperties(SECRET, 0, 7));

        String token = provider.generateToken(1L, "bob");
        Thread.sleep(1_100);

        assertThatThrownBy(() -> provider.parse(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void tokenSignedWithADifferentSecretIsRejected() {
        JwtTokenProvider signer = new JwtTokenProvider(new JwtProperties(SECRET, 30, 7));
        JwtTokenProvider verifier = new JwtTokenProvider(new JwtProperties("a-completely-different-32-byte-secret!!", 30, 7));

        String token = signer.generateToken(1L, "carol");

        assertThatThrownBy(() -> verifier.parse(token)).isInstanceOf(JwtException.class);
    }
}
