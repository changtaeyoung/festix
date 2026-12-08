package com.festix.festix.domain.festival.exception;

import com.festix.festix.common.exception.BusinessException;
import com.festix.festix.common.exception.ErrorCode;

public class FestivalNotFoundException extends BusinessException {

    public FestivalNotFoundException(Long festivalId) {
        super(ErrorCode.FESTIVAL_NOT_FOUND, "페스티벌을 찾을 수 없습니다: id=" + festivalId);
    }
}
