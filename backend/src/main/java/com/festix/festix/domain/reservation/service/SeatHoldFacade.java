package com.festix.festix.domain.reservation.service;

import com.festix.festix.domain.festival.service.FestivalService;
import com.festix.festix.domain.reservation.dto.ReservationHoldResult;
import com.festix.festix.redis.SeatHoldRedisWriter;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Entry point for holding seats: runs the Postgres hold (SeatHoldService,
 * its own transaction) to completion first, then writes the Redis TTL keys.
 * Redis is written only after the Postgres commit — writing it earlier and
 * then hitting a later rollback would leave a Redis key for a seat that's
 * actually still AVAILABLE in Postgres.
 *
 * <p>The ticket-open check runs first, before any seat lock is taken: a
 * request that arrives before opening (the frontend button is only a UI
 * guard, so the API can be called directly) must not touch the lock path.
 */
@Service
@RequiredArgsConstructor
public class SeatHoldFacade {

    private final FestivalService festivalService;
    private final SeatHoldService seatHoldService;
    private final SeatHoldRedisWriter seatHoldRedisWriter;

    public ReservationHoldResult hold(Long userId, Long festivalId, List<Long> seatIds) {
        festivalService.assertTicketOpen(festivalId);
        ReservationHoldResult result = seatHoldService.holdSeats(userId, festivalId, seatIds);
        seatHoldRedisWriter.writeHoldKeys(result.reservationId(), result.seatIds(), result.endTtl());
        return result;
    }
}
