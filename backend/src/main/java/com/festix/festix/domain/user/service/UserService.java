package com.festix.festix.domain.user.service;

import com.festix.festix.domain.user.dto.LoginRequest;
import com.festix.festix.domain.user.dto.LoginResponse;
import com.festix.festix.domain.user.dto.RefreshTokenRequest;
import com.festix.festix.domain.user.dto.RegisterRequest;
import com.festix.festix.domain.user.entity.User;
import com.festix.festix.domain.user.exception.DuplicateCustomIdException;
import com.festix.festix.domain.user.exception.InvalidCredentialsException;
import com.festix.festix.domain.user.exception.InvalidRefreshTokenException;
import com.festix.festix.domain.user.repository.UserRepository;
import com.festix.festix.security.JwtProperties;
import com.festix.festix.security.JwtTokenProvider;
import com.festix.festix.security.RefreshTokenStore;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;
    private final JwtProperties jwtProperties;
    private final RefreshTokenStore refreshTokenStore;

    /**
     * {@code uq_users_custom_id} (see {@code ddl.sql}) is the real guard
     * against a duplicate-registration race — this pre-check only avoids a
     * pointless round trip for the common case. Two concurrent registrations
     * with the same {@code customId} can both pass this check; whichever
     * loses the DB-level race hits the unique constraint instead.
     */
    @Transactional
    public User register(RegisterRequest request) {
        if (userRepository.findByCustomId(request.customId()).isPresent()) {
            throw new DuplicateCustomIdException(request.customId());
        }

        User user = User.builder()
                .customId(request.customId())
                .password(passwordEncoder.encode(request.password()))
                .name(request.name())
                .phone(request.phone())
                .build();

        try {
            return userRepository.save(user);
        } catch (DataIntegrityViolationException e) {
            throw new DuplicateCustomIdException(request.customId());
        }
    }

    /**
     * Same exception for "no such customId" and "wrong password" so a caller
     * can't use this endpoint to enumerate which customIds are registered.
     */
    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        User user = userRepository.findByCustomId(request.customId())
                .orElseThrow(InvalidCredentialsException::new);

        if (!passwordEncoder.matches(request.password(), user.getPassword())) {
            throw new InvalidCredentialsException();
        }

        return issueTokens(user);
    }

    /**
     * Rotation: the presented refresh token is consumed (single use) and a
     * brand-new pair is issued. A replayed or already-rotated token is
     * indistinguishable from an unknown one — both get the same error.
     */
    public LoginResponse refresh(RefreshTokenRequest request) {
        Long userId = refreshTokenStore.consume(request.refreshToken())
                .orElseThrow(InvalidRefreshTokenException::new);
        User user = userRepository.findById(userId)
                .orElseThrow(InvalidRefreshTokenException::new);
        return issueTokens(user);
    }

    /**
     * Idempotent: revoking an unknown or already-revoked token is not an
     * error. Only the refresh token is revoked here — an access token already
     * handed out stays valid until its (short) expiry, which is the cost of
     * keeping access tokens stateless.
     */
    public void logout(RefreshTokenRequest request) {
        refreshTokenStore.revoke(request.refreshToken());
    }

    private LoginResponse issueTokens(User user) {
        String accessToken = jwtTokenProvider.generateToken(user.getId(), user.getCustomId());
        String refreshToken = refreshTokenStore.issue(user.getId());
        return LoginResponse.of(
                accessToken,
                refreshToken,
                jwtProperties.accessTokenExpirationMinutes() * 60,
                jwtProperties.refreshTokenExpirationDays() * 24 * 60 * 60);
    }
}
