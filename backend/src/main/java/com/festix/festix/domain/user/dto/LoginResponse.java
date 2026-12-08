package com.festix.festix.domain.user.dto;

public record LoginResponse(
        String accessToken,
        String refreshToken,
        String tokenType,
        long accessTokenExpiresInSeconds,
        long refreshTokenExpiresInSeconds) {

    public static LoginResponse of(
            String accessToken, String refreshToken, long accessTokenExpiresInSeconds, long refreshTokenExpiresInSeconds) {
        return new LoginResponse(
                accessToken, refreshToken, "Bearer", accessTokenExpiresInSeconds, refreshTokenExpiresInSeconds);
    }
}
