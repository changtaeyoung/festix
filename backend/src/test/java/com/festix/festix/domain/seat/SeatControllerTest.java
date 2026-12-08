package com.festix.festix.domain.seat;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.festix.festix.domain.festival.exception.FestivalNotFoundException;
import com.festix.festix.domain.festival.exception.FestivalNotOpenException;
import com.festix.festix.domain.festival.service.FestivalService;
import com.festix.festix.domain.seat.controller.SeatController;
import com.festix.festix.domain.seat.repository.SeatRepository;
import com.festix.festix.security.JwtProperties;
import com.festix.festix.security.JwtTokenProvider;
import com.festix.festix.security.RestAccessDeniedHandler;
import com.festix.festix.security.RestAuthenticationEntryPoint;
import com.festix.festix.security.SecurityConfig;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = SeatController.class)
@Import({SecurityConfig.class, JwtTokenProvider.class, RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class})
@EnableConfigurationProperties(JwtProperties.class)
class SeatControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    private FestivalService festivalService;

    @MockitoBean
    private SeatRepository seatRepository;

    private String bearer() {
        return "Bearer " + jwtTokenProvider.generateToken(42L, "alice");
    }

    @Test
    void seatLookupBeforeTicketOpenIsRejectedWithoutQueryingSeats() throws Exception {
        doThrow(new FestivalNotOpenException(1L, LocalDateTime.now().plusHours(1)))
                .when(festivalService).assertTicketOpen(1L);

        mockMvc.perform(get("/api/festivals/1/seats").header("Authorization", bearer()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("F002"));

        verifyNoInteractions(seatRepository);
    }

    @Test
    void seatLookupAfterTicketOpenReturnsSeats() throws Exception {
        given(seatRepository.findByFestivalIdOrderByIdAsc(anyLong())).willReturn(List.of());

        mockMvc.perform(get("/api/festivals/1/seats").header("Authorization", bearer()))
                .andExpect(status().isOk());

        verify(festivalService).assertTicketOpen(1L);
    }

    @Test
    void seatLookupForAnUnknownFestivalIsNotFound() throws Exception {
        doThrow(new FestivalNotFoundException(99L)).when(festivalService).assertTicketOpen(99L);

        mockMvc.perform(get("/api/festivals/99/seats").header("Authorization", bearer()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("F001"));
    }
}
