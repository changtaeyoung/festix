package com.festix.festix.domain.festival.controller;

import com.festix.festix.common.response.ApiResponse;
import com.festix.festix.domain.festival.dto.FestivalResponse;
import com.festix.festix.domain.festival.service.FestivalService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class FestivalController {

    private final FestivalService festivalService;

    @GetMapping("/api/festivals")
    public ApiResponse<List<FestivalResponse>> getFestivals() {
        return ApiResponse.success(festivalService.getFestivals());
    }

    @GetMapping("/api/festivals/{festivalId}")
    public ApiResponse<FestivalResponse> getFestival(@PathVariable Long festivalId) {
        return ApiResponse.success(festivalService.getFestival(festivalId));
    }
}
