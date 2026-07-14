package edu.lu.cinelu.booking.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

public record CheckoutRequest(

        @NotBlank(
                message = "Screening ID is required."
        )
        String screeningId,

        @NotEmpty(
                message = "At least one seat is required."
        )
        @Size(
                max = 15,
                message = "Checkout cannot contain more than 15 seats."
        )
        List<
                @NotBlank(
                        message = "Seat ID must not be empty."
                )
                        String
                > seatIds,

        @NotBlank(
                message = "Reservation ID is required."
        )
        String reservationId,

        @NotBlank(
                message = "Customer name is required."
        )
        String customerName,

        @NotBlank(
                message = "Payment method is required."
        )
        String paymentMethod,

        @NotBlank(
                message = "Card last four digits are required."
        )
        @Pattern(
                regexp = "\\d{4}",
                message = "Card last four digits must contain exactly four digits."
        )
        String cardLast4

) {

        /*
         * Keeps older tests compatible.
         */
        public CheckoutRequest(
                List<String> seatIds,
                String reservationId,
                String customerName,
                String paymentMethod,
                String cardLast4
        ) {
                this(
                        "default",
                        seatIds,
                        reservationId,
                        customerName,
                        paymentMethod,
                        cardLast4
                );
        }
}