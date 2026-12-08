package com.festix.festix.security;

import tools.jackson.databind.ObjectMapper;
import com.festix.festix.common.exception.ErrorCode;
import com.festix.festix.common.response.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

/**
 * Rejections at the security-filter-chain level (missing/invalid bearer
 * token) never reach {@code GlobalExceptionHandler} — Spring Security
 * short-circuits before the request hits a controller. This writes the same
 * {@link ApiResponse} error envelope directly so callers see one consistent
 * error shape regardless of where the request was rejected.
 */
@Component
@RequiredArgsConstructor
public class RestAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final ObjectMapper objectMapper;

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response, AuthenticationException authException)
            throws IOException {
        ErrorCode errorCode = ErrorCode.AUTHENTICATION_REQUIRED;
        response.setStatus(errorCode.getStatus().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write(
                objectMapper.writeValueAsString(ApiResponse.error(errorCode.getCode(), errorCode.getMessage())));
    }
}
