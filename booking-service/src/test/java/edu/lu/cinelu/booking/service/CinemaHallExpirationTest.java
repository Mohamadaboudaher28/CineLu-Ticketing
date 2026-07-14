package edu.lu.cinelu.booking.service;

import edu.lu.cinelu.booking.domain.SeatState;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CinemaHallExpirationTest {

    @Test
    void expiredReservationShouldReturnToAvailable() {

        CinemaHall hall = new CinemaHall(
                List.of("A1"),
                Duration.ofMinutes(5)
        );

        assertTrue(
                hall.reserveSeat(
                        "A1",
                        "reservation-1"
                )
        );

        assertEquals(
                SeatState.LOCKED,
                hall.getSeatState("A1")
        );

        /*
         * Simulate time moving six minutes forward.
         * The test does not wait six real minutes.
         */
        Instant simulatedFuture =
                Instant.now().plus(
                        Duration.ofMinutes(6)
                );

        int releasedSeats =
                hall.releaseExpiredSeats(
                        simulatedFuture
                );

        assertEquals(
                1,
                releasedSeats
        );

        assertEquals(
                SeatState.AVAILABLE,
                hall.getSeatState("A1")
        );

        assertNull(
                hall.getReservationId("A1")
        );

        assertNull(
                hall.getLockExpiration("A1")
        );
    }

    @Test
    void nonExpiredReservationShouldRemainLocked() {

        CinemaHall hall = new CinemaHall(
                List.of("A1"),
                Duration.ofMinutes(5)
        );

        assertTrue(
                hall.reserveSeat(
                        "A1",
                        "reservation-1"
                )
        );

        int releasedSeats =
                hall.releaseExpiredSeats(
                        Instant.now()
                );

        assertEquals(
                0,
                releasedSeats
        );

        assertEquals(
                SeatState.LOCKED,
                hall.getSeatState("A1")
        );
    }

    @Test
    void soldSeatShouldNeverBeReleasedByCleanup() {

        CinemaHall hall = new CinemaHall(
                List.of("A1"),
                Duration.ofMinutes(5)
        );

        assertTrue(
                hall.reserveSeat(
                        "A1",
                        "reservation-1"
                )
        );

        assertTrue(
                hall.confirmSeat(
                        "A1",
                        "reservation-1"
                )
        );

        int releasedSeats =
                hall.releaseExpiredSeats(
                        Instant.now().plus(
                                Duration.ofHours(1)
                        )
                );

        assertEquals(
                0,
                releasedSeats
        );

        assertEquals(
                SeatState.SOLD,
                hall.getSeatState("A1")
        );
    }
}