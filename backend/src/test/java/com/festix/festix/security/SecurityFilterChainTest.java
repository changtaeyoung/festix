package com.festix.festix.security;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.festix.festix.domain.festival.service.FestivalService;
import com.festix.festix.domain.reservation.controller.ReservationController;
import com.festix.festix.domain.reservation.dto.ReservationHoldResult;
import com.festix.festix.domain.reservation.service.SeatHoldFacade;
import com.festix.festix.domain.seat.controller.SeatController;
import com.festix.festix.domain.seat.repository.SeatRepository;
import com.festix.festix.domain.user.controller.AuthController;
import com.festix.festix.domain.user.dto.LoginResponse;
import com.festix.festix.domain.user.entity.User;
import com.festix.festix.domain.user.service.UserService;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Exercises the real {@link SecurityConfig} filter chain (not a mocked
 * security context) to verify: public endpoints stay open, protected
 * endpoints reject a missing/invalid bearer token with the project's
 * {@code ApiResponse} error envelope, and a valid token resolves to the
 * correct {@link UserPrincipal} downstream.
 */
@WebMvcTest(controllers = {AuthController.class, ReservationController.class, SeatController.class})
@Import({SecurityConfig.class, JwtTokenProvider.class, RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class})
@EnableConfigurationProperties(JwtProperties.class)
class SecurityFilterChainTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private SeatHoldFacade seatHoldFacade;

    @MockitoBean
    private SeatRepository seatRepository;

    @MockitoBean
    private FestivalService festivalService;

    @Test
    void loginIsPublicEvenWithoutABearerToken() throws Exception {
        given(userService.login(org.mockito.ArgumentMatchers.any()))
                .willReturn(LoginResponse.of("fake-token", "fake-refresh", 1800, 604800));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customId\":\"alice\",\"password\":\"password123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").value("fake-token"));
    }

    @Test
    void registerIsPublicEvenWithoutABearerToken() throws Exception {
        User user = User.builder().id(1L).customId("alice").password("hash").name("Alice").phone("010-0000-0000").build();
        given(userService.register(org.mockito.ArgumentMatchers.any())).willReturn(user);

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customId\":\"alice\",\"password\":\"password123\",\"name\":\"Alice\",\"phone\":\"010-0000-0000\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.customId").value("alice"));
    }

    @Test
    void refreshAndLogoutArePublicBecauseTheRefreshTokenInTheBodyIsTheCredential() throws Exception {
        given(userService.refresh(org.mockito.ArgumentMatchers.any()))
                .willReturn(LoginResponse.of("new-access", "new-refresh", 1800, 604800));

        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"abc\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.refreshToken").value("new-refresh"));

        mockMvc.perform(post("/api/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"abc\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void seatLookupWithoutABearerTokenIsRejected() throws Exception {
        mockMvc.perform(get("/api/festivals/1/seats"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("U000"));
    }

    @Test
    void seatLookupWithAValidBearerTokenSucceeds() throws Exception {
        given(seatRepository.findByFestivalIdOrderByIdAsc(anyLong())).willReturn(List.of());

        mockMvc.perform(get("/api/festivals/1/seats")
                        .header("Authorization", "Bearer " + jwtTokenProvider.generateToken(42L, "alice")))
                .andExpect(status().isOk());
    }

    @Test
    void reservationHoldWithoutABearerTokenIsRejectedWithTheApiResponseEnvelope() throws Exception {
        mockMvc.perform(post("/api/festivals/1/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"seatIds\":[1,2]}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("U000"));
    }

    @Test
    void reservationHoldWithAnInvalidBearerTokenIsRejected() throws Exception {
        mockMvc.perform(post("/api/festivals/1/reservations")
                        .header("Authorization", "Bearer not-a-real-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"seatIds\":[1,2]}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void reservationHoldWithAValidBearerTokenResolvesTheAuthenticatedUserId() throws Exception {
        String token = jwtTokenProvider.generateToken(42L, "alice");
        given(seatHoldFacade.hold(org.mockito.ArgumentMatchers.eq(42L), org.mockito.ArgumentMatchers.eq(1L), org.mockito.ArgumentMatchers.any()))
                .willReturn(new ReservationHoldResult(100L, List.of(1L, 2L), LocalDateTime.now().plusMinutes(5)));

        mockMvc.perform(post("/api/festivals/1/reservations")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"seatIds\":[1,2]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.reservationId").value(100));
    }
}
