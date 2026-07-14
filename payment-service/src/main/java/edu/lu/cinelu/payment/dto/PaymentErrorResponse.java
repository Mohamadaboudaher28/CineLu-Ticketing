package edu.lu.cinelu.payment.dto;

import java.time.Instant;

public record PaymentErrorResponse(
        int status,
        String error,
        String message,
        Instant timestamp
) {
}