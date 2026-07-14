package edu.lu.cinelu.booking.domain;

import java.time.Instant;

public record SeatSnapshot(
        String seatId,
        SeatState state,
        Instant lockExpiresAt
) {
}