package com.festix.festix.common.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public enum ErrorCode {

    INVALID_INPUT_VALUE(HttpStatus.BAD_REQUEST, "C001", "입력값이 올바르지 않습니다"),
    ENTITY_NOT_FOUND(HttpStatus.NOT_FOUND, "C002", "대상을 찾을 수 없습니다"),
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "C003", "허용되지 않는 메서드입니다"),
    INTERNAL_SERVER_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "C004", "서버 내부 오류입니다"),

    SEAT_NOT_FOUND(HttpStatus.NOT_FOUND, "S001", "좌석을 찾을 수 없습니다"),
    SEAT_FESTIVAL_MISMATCH(HttpStatus.BAD_REQUEST, "S002", "좌석이 요청한 페스티벌에 속하지 않습니다"),
    SEAT_UNAVAILABLE(HttpStatus.CONFLICT, "S003", "좌석을 이용할 수 없습니다"),

    FESTIVAL_NOT_FOUND(HttpStatus.NOT_FOUND, "F001", "페스티벌을 찾을 수 없습니다"),
    FESTIVAL_NOT_OPEN(HttpStatus.CONFLICT, "F002", "아직 티켓 오픈 전입니다"),

    RESERVATION_NOT_FOUND(HttpStatus.NOT_FOUND, "R001", "예약을 찾을 수 없습니다"),
    SEAT_HOLD_EXPIRED(HttpStatus.CONFLICT, "R002", "좌석 홀드가 만료되었거나 더 이상 이 예약 소유가 아닙니다"),

    PAYMENT_NOT_FOUND(HttpStatus.NOT_FOUND, "P001", "결제를 찾을 수 없습니다"),
    PAYMENT_STATE_CONFLICT(HttpStatus.CONFLICT, "P002", "결제가 요구되는 상태가 아닙니다"),
    PAYMENT_ALREADY_EXISTS(HttpStatus.CONFLICT, "P003", "이미 진행 중이거나 완료된 결제가 있는 예약입니다"),
    PAYMENT_ACCESS_DENIED(HttpStatus.FORBIDDEN, "P004", "이 예약의 결제에 접근할 권한이 없습니다"),

    AUTHENTICATION_REQUIRED(HttpStatus.UNAUTHORIZED, "U000", "인증이 필요합니다"),
    DUPLICATE_CUSTOM_ID(HttpStatus.CONFLICT, "U001", "이미 사용 중인 아이디입니다"),
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "U002", "아이디 또는 비밀번호가 올바르지 않습니다"),
    INVALID_REFRESH_TOKEN(HttpStatus.UNAUTHORIZED, "U003", "리프레시 토큰이 유효하지 않거나 만료되었습니다"),

    ACCESS_DENIED(HttpStatus.FORBIDDEN, "C005", "접근이 거부되었습니다");

    private final HttpStatus status;
    private final String code;
    private final String message;

    ErrorCode(HttpStatus status, String code, String message) {
        this.status = status;
        this.code = code;
        this.message = message;
    }
}
