package com.festix.festix.domain.user.exception;

import com.festix.festix.common.exception.BusinessException;
import com.festix.festix.common.exception.ErrorCode;

public class DuplicateCustomIdException extends BusinessException {

    public DuplicateCustomIdException(String customId) {
        super(ErrorCode.DUPLICATE_CUSTOM_ID, "custom_id is already in use: " + customId);
    }
}
