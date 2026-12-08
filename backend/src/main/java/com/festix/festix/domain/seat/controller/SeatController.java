package com.festix.festix.domain.seat.controller;

import com.festix.festix.common.response.ApiResponse;
import com.festix.festix.domain.festival.service.FestivalService;
import com.festix.festix.domain.seat.dto.SeatSummaryResponse;
import com.festix.festix.domain.seat.repository.SeatRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class SeatController {

    private final FestivalService festivalService;
    private final SeatRepository seatRepository;

    @GetMapping("/api/festivals/{festivalId}/seats")
    public ApiResponse<List<SeatSummaryResponse>> getSeats(@PathVariable Long festivalId) {
        festivalService.assertTicketOpen(festivalId);
        List<SeatSummaryResponse> seats = seatRepository.findByFestivalIdOrderByIdAsc(festivalId).stream()
                .map(SeatSummaryResponse::from)
                .toList();
        return ApiResponse.success(seats);
    }
}
