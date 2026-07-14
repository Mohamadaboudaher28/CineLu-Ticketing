package edu.lu.cinelu.booking.payment;

import java.math.BigDecimal;
import java.time.Instant;

public record PaymentGatewayResponse(
        RemotePaymentStatus status,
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