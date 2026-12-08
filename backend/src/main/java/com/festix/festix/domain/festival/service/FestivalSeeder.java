package com.festix.festix.domain.festival.service;

import com.festix.festix.domain.festival.entity.Festival;
import com.festix.festix.domain.festival.repository.FestivalRepository;
import com.festix.festix.domain.seat.entity.Seat;
import com.festix.festix.domain.seat.repository.SeatRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 로컬 개발/부하 테스트용 가상 데이터. {@code seed} 프로파일을 켰을 때만 동작한다
 * (예: {@code ./gradlew bootRun --args='--spring.profiles.active=seed'}).
 * Flyway 마이그레이션이 아니라 프로파일 러너로 둔 이유: 마이그레이션에 넣으면
 * 테스트와 운영 DB에도 가상 데이터가 섞인다. 이미 페스티벌이 있으면 아무것도 하지 않는다(멱등).
 */
@Slf4j
@Component
@Profile("seed")
@RequiredArgsConstructor
public class FestivalSeeder implements ApplicationRunner {

    private final FestivalRepository festivalRepository;
    private final SeatRepository seatRepository;
    private final Clock clock;

    @Override
    public void run(ApplicationArguments args) {
        seedIfEmpty();
    }

    /**
     * 2개는 이미 오픈, 1개는 7일 뒤 오픈 — 오픈 전 선점 거부(FESTIVAL_NOT_OPEN)를 바로 확인할 수 있다.
     *
     * @return 새로 만들었으면 true, 이미 데이터가 있어 건너뛰었으면 false
     */
    @Transactional
    public boolean seedIfEmpty() {
        if (festivalRepository.count() > 0) {
            log.info("페스티벌 데이터가 이미 있어 시드를 건너뜁니다.");
            return false;
        }

        LocalDateTime now = LocalDateTime.now(clock);
        LocalDate today = now.toLocalDate();

        createFestival("썸머 록 페스티벌", today.plusDays(30), "서울 올림픽공원", now.minusHours(1), 100);
        createFestival("재즈 나이트 페스티벌", today.plusDays(45), "부산 해운대 특설무대", now.minusHours(1), 150);
        createFestival("일렉트로닉 선셋 페스티벌", today.plusDays(60), "인천 송도 달빛공원", now.plusDays(7), 200);

        log.info("시드 데이터 생성 완료: 페스티벌 3개, 좌석 450개");
        return true;
    }

    private void createFestival(String name, LocalDate eventDate, String location,
                                LocalDateTime ticketOpenAt, int seatCount) {
        Festival festival = festivalRepository.save(Festival.builder()
                .name(name)
                .eventDate(eventDate)
                .location(location)
                .ticketOpenAt(ticketOpenAt)
                .build());

        List<Seat> seats = new ArrayList<>(seatCount);
        for (int i = 0; i < seatCount; i++) {
            seats.add(Seat.builder()
                    .festival(festival)
                    .price(priceOf(i, seatCount))
                    .build());
        }
        seatRepository.saveAll(seats);
    }

    /** 앞 20% VIP, 다음 30% R석, 나머지 S석. */
    private static BigDecimal priceOf(int index, int total) {
        if (index < total * 0.2) {
            return BigDecimal.valueOf(150_000);
        }
        if (index < total * 0.5) {
            return BigDecimal.valueOf(100_000);
        }
        return BigDecimal.valueOf(70_000);
    }
}
