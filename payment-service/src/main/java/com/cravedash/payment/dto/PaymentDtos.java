package com.cravedash.payment.dto;

import com.cravedash.payment.entity.PaymentMethod;
import com.cravedash.payment.entity.PaymentStatus;

import java.math.BigDecimal;
import java.time.Instant;

public final class PaymentDtos {

    private PaymentDtos() {
    }

    public record PaymentDetailsResponse(
            Long id,
            String transactionReference,
            String idempotencyKey,
            String orderNumber,
            Long customerId,
            Long restaurantId,
            BigDecimal amount,
            String currency,
            PaymentMethod paymentMethod,
            PaymentStatus status,
            String failureReason,
            Instant createdAt,
            Instant updatedAt
    ) {
    }
}
