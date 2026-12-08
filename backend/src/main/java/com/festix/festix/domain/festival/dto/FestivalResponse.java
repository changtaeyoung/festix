package com.festix.festix.domain.festival.dto;

import com.festix.festix.domain.festival.entity.Festival;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * {@code open}은 요청 시점의 서버 시각으로 계산한 값이며 저장하지 않는다.
 * 프론트의 카운트다운은 클라이언트 시계 오차가 있을 수 있으므로 최종 판정은 서버가 한다.
 */
public record FestivalResponse(
        Long id,
        String name,
        LocalDate eventDate,
        String location,
        LocalDateTime ticketOpenAt,
        boolean open) {

    public static FestivalResponse from(Festival festival, LocalDateTime now) {
        return new FestivalResponse(
                festival.getId(),
                festival.getName(),
                festival.getEventDate(),
                festival.getLocation(),
                festival.getTicketOpenAt(),
                festival.isOpen(now));
    }
}
