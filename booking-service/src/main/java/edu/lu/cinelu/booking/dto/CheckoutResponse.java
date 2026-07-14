package edu.lu.cinelu.booking.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record CheckoutResponse(
        CheckoutStatus status,
        String screeningId,
        List<String> seatIds,
        String reservationId,
        String transactionId,
        BigDecimal amount,
        String currency,
        String paymentDisplay,
        String traceId,
        boolean idempotentReplay,
        Instant processedAt,
        String message
) {

    /*
     * Keeps older code and tests compatible.
     */
    public CheckoutResponse(
            CheckoutStatus status,
            List<String> seatIds,
            String reservationId,
            String transactionId,
            BigDecimal amount,
            String currency,
            String paymentDisplay,
            String traceId,
            boolean idempotentReplay,
            Instant processedAt,
            String message
    ) {
        this(
                status,
                "default",
                seatIds,
                reservationId,
                transactionId,
                amount,
                currency,
                paymentDisplay,
                traceId,
                idempotentReplay,
                processedAt,
                message
        );
    }
}