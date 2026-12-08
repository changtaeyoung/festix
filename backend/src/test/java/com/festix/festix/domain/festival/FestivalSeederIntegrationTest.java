package com.festix.festix.domain.festival;

import static org.assertj.core.api.Assertions.assertThat;

import com.festix.festix.domain.festival.entity.Festival;
import com.festix.festix.domain.festival.repository.FestivalRepository;
import com.festix.festix.domain.festival.service.FestivalSeeder;
import com.festix.festix.domain.seat.repository.SeatRepository;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * seed 프로파일에서 기동 시 러너가 실제로 데이터를 만들고, 다시 실행해도 중복이 생기지 않는지
 * 실제 Postgres(V4 마이그레이션 포함)로 검증한다.
 */
@SpringBootTest
@ActiveProfiles("seed")
@Testcontainers
class FestivalSeederIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Container
    static GenericContainer redis = new GenericContainer("redis:7-alpine").withExposedPorts(6379);

    @DynamicPropertySource
    static void redisProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", redis::getHost);
        registry.add("spring.data.redis.port", () -> redis.getMappedPort(6379));
    }

    @Autowired
    private FestivalSeeder festivalSeeder;
    @Autowired
    private FestivalRepository festivalRepository;
    @Autowired
    private SeatRepository seatRepository;

    @Test
    void seedsThreeFestivalsOnStartupAndIsIdempotent() {
        assertThat(festivalRepository.count()).isEqualTo(3);
        assertThat(seatRepository.count()).isEqualTo(450);

        boolean createdAgain = festivalSeeder.seedIfEmpty();

        assertThat(createdAgain).isFalse();
        assertThat(festivalRepository.count()).isEqualTo(3);
        assertThat(seatRepository.count()).isEqualTo(450);
    }

    @Test
    void twoFestivalsAreAlreadyOpenAndOneIsInTheFuture() {
        LocalDateTime now = LocalDateTime.now();
        List<Festival> festivals = festivalRepository.findAll();

        assertThat(festivals.stream().filter(f -> f.isOpen(now))).hasSize(2);
        assertThat(festivals.stream().filter(f -> !f.isOpen(now))).hasSize(1);
    }
}
