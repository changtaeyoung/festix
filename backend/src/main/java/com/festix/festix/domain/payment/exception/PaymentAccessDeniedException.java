package com.festix.festix.domain.payment.exception;

import com.festix.festix.common.exception.BusinessException;
import com.festix.festix.common.exception.ErrorCode;

/**
 * Thrown when the authenticated principal is not the owner of the
 * reservation behind a payment operation (startPayment/confirmPayment/
 * refundPayment). {@code resourceId} is a reservationId for startPayment
 * (no payment exists yet) or a paymentId for the other two.
 */
public class PaymentAccessDeniedException extends BusinessException {

    public PaymentAccessDeniedException(Long resourceId, Long requesterId) {
        super(ErrorCode.PAYMENT_ACCESS_DENIED, "Requester does not own this reservation/payment: id=" + resourceId
                + ", requesterId=" + requesterId);
    }
}
