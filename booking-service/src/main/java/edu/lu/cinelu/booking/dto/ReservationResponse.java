package edu.lu.cinelu.booking.dto;

import java.time.Instant;
import java.util.List;

public record ReservationResponse(
        ReservationStatus status,
        String screeningId,
        List<String> seatIds,
        String reservationId,
        String message,
        Instant lockExpiresAt,
        String processingThread
) {

    /*
     * Keeps older code and tests compatible.
     */
    public ReservationResponse(
            ReservationStatus status,
            List<String> seatIds,
            String reservationId,
            String message,
            Instant lockExpiresAt,
            String processingThread
    ) {
        this(
                status,
                "default",
                seatIds,
                reservationId,
                message,
                lockExpiresAt,
                processingThread
        );
    }
}