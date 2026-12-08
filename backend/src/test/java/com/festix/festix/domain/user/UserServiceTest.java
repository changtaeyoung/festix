package com.festix.festix.domain.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.festix.festix.domain.user.dto.LoginRequest;
import com.festix.festix.domain.user.dto.LoginResponse;
import com.festix.festix.domain.user.dto.RefreshTokenRequest;
import com.festix.festix.domain.user.dto.RegisterRequest;
import com.festix.festix.domain.user.entity.User;
import com.festix.festix.domain.user.exception.DuplicateCustomIdException;
import com.festix.festix.domain.user.exception.InvalidCredentialsException;
import com.festix.festix.domain.user.exception.InvalidRefreshTokenException;
import com.festix.festix.domain.user.repository.UserRepository;
import com.festix.festix.domain.user.service.UserService;
import com.festix.festix.security.JwtProperties;
import com.festix.festix.security.JwtTokenProvider;
import com.festix.festix.security.RefreshTokenStore;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    private static final JwtProperties PROPS =
            new JwtProperties("test-secret-key-at-least-32-bytes-long-for-hs256", 30, 7);

    @Mock
    private UserRepository userRepository;

    @Mock
    private RefreshTokenStore refreshTokenStore;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private UserService userService;
    private User alice;

    @BeforeEach
    void setUp() {
        userService = new UserService(
                userRepository, passwordEncoder, new JwtTokenProvider(PROPS), PROPS, refreshTokenStore);
        alice = User.builder().id(1L).customId("alice").password(passwordEncoder.encode("password123"))
                .name("Alice").phone("010-0000-0000").build();
    }

    @Test
    void register_storesAHashedPasswordNotThePlaintext() {
        given(userRepository.findByCustomId("alice")).willReturn(Optional.empty());
        given(userRepository.save(any(User.class))).willAnswer(inv -> inv.getArgument(0));

        User saved = userService.register(new RegisterRequest("alice", "password123", "Alice", "010-0000-0000"));

        assertThat(saved.getPassword()).isNotEqualTo("password123");
        assertThat(passwordEncoder.matches("password123", saved.getPassword())).isTrue();
    }

    @Test
    void register_rejectsADuplicateCustomIdOnThePreCheck() {
        given(userRepository.findByCustomId("alice")).willReturn(Optional.of(alice));

        assertThatThrownBy(() -> userService.register(new RegisterRequest("alice", "password123", "A", "010")))
                .isInstanceOf(DuplicateCustomIdException.class);
        verify(userRepository, never()).save(any());
    }

    @Test
    void register_mapsTheDbUniqueConstraintRaceToTheSameDuplicateError() {
        given(userRepository.findByCustomId("alice")).willReturn(Optional.empty());
        given(userRepository.save(any(User.class))).willThrow(new DataIntegrityViolationException("uq_users_custom_id"));

        assertThatThrownBy(() -> userService.register(new RegisterRequest("alice", "password123", "A", "010")))
                .isInstanceOf(DuplicateCustomIdException.class);
    }

    @Test
    void login_issuesBothAccessAndRefreshTokens() {
        given(userRepository.findByCustomId("alice")).willReturn(Optional.of(alice));
        given(refreshTokenStore.issue(1L)).willReturn("refresh-1");

        LoginResponse response = userService.login(new LoginRequest("alice", "password123"));

        assertThat(response.accessToken()).isNotBlank();
        assertThat(response.refreshToken()).isEqualTo("refresh-1");
        assertThat(response.accessTokenExpiresInSeconds()).isEqualTo(30 * 60);
        assertThat(response.refreshTokenExpiresInSeconds()).isEqualTo(7 * 24 * 60 * 60);
    }

    @Test
    void login_wrongPasswordAndUnknownUserGetTheSameErrorAndNoTokenIsIssued() {
        given(userRepository.findByCustomId("alice")).willReturn(Optional.of(alice));
        given(userRepository.findByCustomId("ghost")).willReturn(Optional.empty());

        assertThatThrownBy(() -> userService.login(new LoginRequest("alice", "wrong-password")))
                .isInstanceOf(InvalidCredentialsException.class);
        assertThatThrownBy(() -> userService.login(new LoginRequest("ghost", "password123")))
                .isInstanceOf(InvalidCredentialsException.class);
        verify(refreshTokenStore, never()).issue(any());
    }

    @Test
    void refresh_consumesTheOldTokenAndIssuesANewPair() {
        given(refreshTokenStore.consume("old")).willReturn(Optional.of(1L));
        given(userRepository.findById(1L)).willReturn(Optional.of(alice));
        given(refreshTokenStore.issue(1L)).willReturn("new");

        LoginResponse response = userService.refresh(new RefreshTokenRequest("old"));

        assertThat(response.refreshToken()).isEqualTo("new");
        assertThat(response.accessToken()).isNotBlank();
        verify(refreshTokenStore).consume("old");
    }

    @Test
    void refresh_rejectsAnUnknownExpiredOrAlreadyUsedToken() {
        given(refreshTokenStore.consume("bad")).willReturn(Optional.empty());

        assertThatThrownBy(() -> userService.refresh(new RefreshTokenRequest("bad")))
                .isInstanceOf(InvalidRefreshTokenException.class);
        verify(refreshTokenStore, never()).issue(any());
    }

    @Test
    void refresh_rejectsATokenWhoseUserNoLongerExists() {
        given(refreshTokenStore.consume("orphan")).willReturn(Optional.of(404L));
        given(userRepository.findById(404L)).willReturn(Optional.empty());

        assertThatThrownBy(() -> userService.refresh(new RefreshTokenRequest("orphan")))
                .isInstanceOf(InvalidRefreshTokenException.class);
    }

    @Test
    void logout_revokesTheRefreshToken() {
        userService.logout(new RefreshTokenRequest("to-revoke"));

        verify(refreshTokenStore).revoke("to-revoke");
    }
}
