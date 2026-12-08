package com.festix.festix.domain.reservation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.festix.festix.domain.festival.exception.FestivalNotOpenException;
import com.festix.festix.domain.festival.service.FestivalService;
import com.festix.festix.domain.reservation.dto.ReservationHoldResult;
import com.festix.festix.domain.reservation.service.SeatHoldFacade;
import com.festix.festix.domain.reservation.service.SeatHoldService;
import com.festix.festix.redis.SeatHoldRedisWriter;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SeatHoldFacadeTest {

    @Mock
    private FestivalService festivalService;
    @Mock
    private SeatHoldService seatHoldService;
    @Mock
    private SeatHoldRedisWriter seatHoldRedisWriter;

    @InjectMocks
    private SeatHoldFacade facade;

    @Test
    void hold_rejectsBeforeOpeningWithoutTouchingTheLockPathOrRedis() {
        doThrow(new FestivalNotOpenException(1L, LocalDateTime.now().plusHours(1)))
                .when(festivalService).assertTicketOpen(1L);

        assertThatThrownBy(() -> facade.hold(42L, 1L, List.of(1L, 2L)))
                .isInstanceOf(FestivalNotOpenException.class);

        verifyNoInteractions(seatHoldService, seatHoldRedisWriter);
    }

    @Test
    void hold_checksOpeningFirstThenHoldsThenWritesRedis() {
        LocalDateTime endTtl = LocalDateTime.now().plusMinutes(5);
        ReservationHoldResult result = new ReservationHoldResult(100L, List.of(1L, 2L), endTtl);
        given(seatHoldService.holdSeats(42L, 1L, List.of(1L, 2L))).willReturn(result);

        ReservationHoldResult actual = facade.hold(42L, 1L, List.of(1L, 2L));

        assertThat(actual).isSameAs(result);
        InOrder order = inOrder(festivalService, seatHoldService, seatHoldRedisWriter);
        order.verify(festivalService).assertTicketOpen(1L);
        order.verify(seatHoldService).holdSeats(42L, 1L, List.of(1L, 2L));
        order.verify(seatHoldRedisWriter).writeHoldKeys(100L, List.of(1L, 2L), endTtl);
    }
}
