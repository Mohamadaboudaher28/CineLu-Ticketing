package edu.lu.cinelu.booking.payment;

import java.math.BigDecimal;

public record PaymentGatewayRequest(
        String reservationId,
        String customerName,
        BigDecimal amount,
        String currency,
        String paymentMethod,
        String cardLast4,
        String idempotencyKey,
        String traceId
) {
}