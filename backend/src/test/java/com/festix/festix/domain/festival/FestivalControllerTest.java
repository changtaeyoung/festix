package com.festix.festix.domain.festival;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.festix.festix.domain.festival.controller.FestivalController;
import com.festix.festix.domain.festival.dto.FestivalResponse;
import com.festix.festix.domain.festival.exception.FestivalNotFoundException;
import com.festix.festix.domain.festival.service.FestivalService;
import com.festix.festix.security.JwtProperties;
import com.festix.festix.security.JwtTokenProvider;
import com.festix.festix.security.RestAccessDeniedHandler;
import com.festix.festix.security.RestAuthenticationEntryPoint;
import com.festix.festix.security.SecurityConfig;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = FestivalController.class)
@Import({SecurityConfig.class, JwtTokenProvider.class, RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class})
@EnableConfigurationProperties(JwtProperties.class)
class FestivalControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    private FestivalService festivalService;

    private String bearer() {
        return "Bearer " + jwtTokenProvider.generateToken(42L, "alice");
    }

    private FestivalResponse sample(long id, boolean open) {
        return new FestivalResponse(id, "썸머 록 페스티벌", LocalDate.of(2027, 1, 15), "서울",
                LocalDateTime.of(2026, 12, 20, 10, 0), open);
    }

    @Test
    void festivalListRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/festivals"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("U000"));
    }

    @Test
    void festivalListReturnsFestivalsWithOpenFlag() throws Exception {
        given(festivalService.getFestivals()).willReturn(List.of(sample(1L, true), sample(2L, false)));

        mockMvc.perform(get("/api/festivals").header("Authorization", bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].open").value(true))
                .andExpect(jsonPath("$.data[1].open").value(false))
                .andExpect(jsonPath("$.data[0].ticketOpenAt").exists());
    }

    @Test
    void festivalDetailReturns404ForUnknownId() throws Exception {
        given(festivalService.getFestival(99L)).willThrow(new FestivalNotFoundException(99L));

        mockMvc.perform(get("/api/festivals/99").header("Authorization", bearer()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("F001"));
    }
}
