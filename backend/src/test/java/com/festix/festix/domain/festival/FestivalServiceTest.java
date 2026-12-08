package com.festix.festix.domain.festival;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

import com.festix.festix.domain.festival.dto.FestivalResponse;
import com.festix.festix.domain.festival.entity.Festival;
import com.festix.festix.domain.festival.exception.FestivalNotFoundException;
import com.festix.festix.domain.festival.exception.FestivalNotOpenException;
import com.festix.festix.domain.festival.repository.FestivalRepository;
import com.festix.festix.domain.festival.service.FestivalService;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class FestivalServiceTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Seoul");
    private static final LocalDateTime OPEN_AT = LocalDateTime.of(2026, 12, 20, 10, 0, 0);

    @Mock
    private FestivalRepository festivalRepository;

    private FestivalService serviceAt(LocalDateTime now) {
        Clock clock = Clock.fixed(now.atZone(ZONE).toInstant(), ZONE);
        return new FestivalService(festivalRepository, clock);
    }

    private Festival festival(long id) {
        return Festival.builder().id(id).name("테스트 페스티벌").eventDate(LocalDate.of(2027, 1, 15))
                .location("서울").ticketOpenAt(OPEN_AT).build();
    }

    @Test
    void assertTicketOpen_rejectsOneSecondBeforeOpening() {
        given(festivalRepository.findById(1L)).willReturn(Optional.of(festival(1L)));

        assertThatThrownBy(() -> serviceAt(OPEN_AT.minusSeconds(1)).assertTicketOpen(1L))
                .isInstanceOf(FestivalNotOpenException.class);
    }

    @Test
    void assertTicketOpen_allowsExactlyAtOpeningTime() {
        given(festivalRepository.findById(1L)).willReturn(Optional.of(festival(1L)));

        assertThatCode(() -> serviceAt(OPEN_AT).assertTicketOpen(1L)).doesNotThrowAnyException();
    }

    @Test
    void assertTicketOpen_allowsAfterOpening() {
        given(festivalRepository.findById(1L)).willReturn(Optional.of(festival(1L)));

        assertThatCode(() -> serviceAt(OPEN_AT.plusHours(3)).assertTicketOpen(1L)).doesNotThrowAnyException();
    }

    @Test
    void assertTicketOpen_throwsNotFoundForUnknownFestival() {
        given(festivalRepository.findById(99L)).willReturn(Optional.empty());

        assertThatThrownBy(() -> serviceAt(OPEN_AT).assertTicketOpen(99L))
                .isInstanceOf(FestivalNotFoundException.class);
    }

    @Test
    void getFestival_reportsOpenFlagFromTheServerClock() {
        given(festivalRepository.findById(1L)).willReturn(Optional.of(festival(1L)));

        assertThat(serviceAt(OPEN_AT.minusMinutes(1)).getFestival(1L).open()).isFalse();
        assertThat(serviceAt(OPEN_AT).getFestival(1L).open()).isTrue();
    }

    @Test
    void getFestivals_mapsEveryFestivalWithItsOpenFlag() {
        given(festivalRepository.findAllByOrderByEventDateAscIdAsc()).willReturn(List.of(festival(1L), festival(2L)));

        List<FestivalResponse> result = serviceAt(OPEN_AT.minusHours(1)).getFestivals();

        assertThat(result).extracting(FestivalResponse::id).containsExactly(1L, 2L);
        assertThat(result).allMatch(r -> !r.open());
    }
}
