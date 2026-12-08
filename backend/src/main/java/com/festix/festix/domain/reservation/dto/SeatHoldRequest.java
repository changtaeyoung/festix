package com.festix.festix.domain.reservation.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;

public record SeatHoldRequest(
        @NotEmpty List<@NotNull Long> seatIds) {
}
