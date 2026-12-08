package com.festix.festix.domain.user.dto;

import jakarta.validation.constraints.NotBlank;

public record LoginRequest(
        @NotBlank String customId,
        @NotBlank String password) {
}
