package edu.lu.cinelu.payment.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record PaymentResponse(
        PaymentStatus status,
        String transactionId,
        String reservationId,
        BigDecimal amount,
        String currency,
        String paymentMethod,
        String cardLast4,
        String idempotencyKey,
        String traceId,
        boolean idempotentReplay,
        Instant processedAt,
        String message
) {
}