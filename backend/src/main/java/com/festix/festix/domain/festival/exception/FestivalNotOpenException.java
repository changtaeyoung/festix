package com.festix.festix.domain.festival.exception;

import com.festix.festix.common.exception.BusinessException;
import com.festix.festix.common.exception.ErrorCode;
import java.time.LocalDateTime;

public class FestivalNotOpenException extends BusinessException {

    public FestivalNotOpenException(Long festivalId, LocalDateTime ticketOpenAt) {
        super(ErrorCode.FESTIVAL_NOT_OPEN,
                "아직 티켓 오픈 전입니다: festivalId=" + festivalId + ", 오픈 시각=" + ticketOpenAt);
    }
}
