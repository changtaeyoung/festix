package com.festix.festix.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Bound from {@code festix.jwt.*}. {@code secret} must be at least 32 bytes
 * (HS256 requirement) once UTF-8 encoded, and is read from the
 * {@code JWT_SECRET} environment variable (see application.yaml).
 */
@ConfigurationProperties(prefix = "festix.jwt")
public record JwtProperties(String secret, long accessTokenExpirationMinutes, long refreshTokenExpirationDays) {
}
