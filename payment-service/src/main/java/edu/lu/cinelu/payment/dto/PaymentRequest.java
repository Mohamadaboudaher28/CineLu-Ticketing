package edu.lu.cinelu.payment.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.math.BigDecimal;

public record PaymentRequest(

        @NotBlank(message = "Reservation ID is required.")
        String reservationId,

        @NotBlank(message = "Customer name is required.")
        String customerName,

        @NotNull(message = "Payment amount is required.")
        @DecimalMin(
                value = "0.01",
                message = "Payment amount must be positive."
        )
        BigDecimal amount,

        @NotBlank(message = "Currency is required.")
        String currency,

        @NotBlank(message = "Payment method is required.")
        String paymentMethod,

        @NotBlank(message = "Card last four digits are required.")
        @Pattern(
                regexp = "\\d{4}",
                message = "Card last four digits must contain exactly four digits."
        )
        String cardLast4,

        @NotBlank(message = "Idempotency key is required.")
        String idempotencyKey,

        @NotBlank(message = "Trace ID is required.")
        String traceId

) {
}