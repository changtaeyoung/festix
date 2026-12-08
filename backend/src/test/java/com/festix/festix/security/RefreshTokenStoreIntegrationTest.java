package com.festix.festix.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Runs against a real Redis because the guarantees under test — atomic
 * GETDEL rotation, TTL, and "only a hash is stored" — are Redis behaviours a
 * mock would just assert back at us.
 */
@Testcontainers
class RefreshTokenStoreIntegrationTest {

    @Container
    static GenericContainer<?> redis = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    private static LettuceConnectionFactory connectionFactory;
    private static StringRedisTemplate redisTemplate;
    private static RefreshTokenStore store;

    @BeforeAll
    static void setUp() {
        connectionFactory = new LettuceConnectionFactory(redis.getHost(), redis.getMappedPort(6379));
        connectionFactory.afterPropertiesSet();
        redisTemplate = new StringRedisTemplate(connectionFactory);
        redisTemplate.afterPropertiesSet();
        store = new RefreshTokenStore(redisTemplate, new JwtProperties("unused-secret", 30, 7));
    }

    @AfterAll
    static void tearDown() {
        connectionFactory.destroy();
    }

    @Test
    void consumeReturnsTheOwnerOnceThenNothing() {
        String token = store.issue(42L);

        assertThat(store.consume(token)).contains(42L);
        assertThat(store.consume(token)).isEmpty();
    }

    @Test
    void revokedTokenCanNoLongerBeConsumed() {
        String token = store.issue(7L);

        store.revoke(token);

        assertThat(store.consume(token)).isEmpty();
    }

    @Test
    void revokingAnUnknownTokenIsHarmless() {
        store.revoke("never-issued");

        assertThat(store.consume("never-issued")).isEmpty();
    }

    @Test
    void tokensAreUniquePerIssue() {
        assertThat(store.issue(1L)).isNotEqualTo(store.issue(1L));
    }

    @Test
    void redisHoldsOnlyTheHashAndTheKeyExpiresWithinTheRefreshLifetime() {
        String token = store.issue(99L);

        Set<String> keys = redisTemplate.keys("auth:refresh:*");
        assertThat(keys).isNotEmpty().noneMatch(k -> k.contains(token));

        String key = keys.stream()
                .filter(k -> "99".equals(redisTemplate.opsForValue().get(k)))
                .findFirst().orElseThrow();
        Long ttlSeconds = redisTemplate.getExpire(key);
        assertThat(ttlSeconds).isPositive().isLessThanOrEqualTo(Duration.ofDays(7).toSeconds());
    }

    @Test
    void concurrentRotationOfTheSameTokenHasExactlyOneWinner() throws Exception {
        String token = store.issue(5L);
        int threads = 8;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch go = new CountDownLatch(1);
        AtomicInteger winners = new AtomicInteger();

        for (int i = 0; i < threads; i++) {
            pool.submit(() -> {
                ready.countDown();
                go.await();
                Optional<Long> result = store.consume(token);
                if (result.isPresent()) {
                    winners.incrementAndGet();
                }
                return null;
            });
        }
        ready.await();
        go.countDown();
        pool.shutdown();
        assertThat(pool.awaitTermination(10, java.util.concurrent.TimeUnit.SECONDS)).isTrue();

        assertThat(winners.get()).isEqualTo(1);
    }
}
