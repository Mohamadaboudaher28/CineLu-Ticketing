package edu.lu.cinelu.booking.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public record ReservationRequest(

        @NotBlank(
                message = "Screening ID is required."
        )
        String screeningId,

        @NotEmpty(
                message = "At least one seat is required."
        )
        @Size(
                max = 15,
                message = "A reservation cannot contain more than 15 seats."
        )
        List<
                @NotBlank(
                        message = "Seat ID must not be empty."
                )
                        String
                > seatIds

) {

        /*
         * Keeps older tests compatible.
         */
        public ReservationRequest(
                List<String> seatIds
        ) {
                this(
                        "default",
                        seatIds
                );
        }
}