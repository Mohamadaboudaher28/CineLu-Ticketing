package edu.lu.cinelu.booking.service;

import edu.lu.cinelu.booking.domain.SeatState;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CinemaHallTest {

    @Test
    void seatShouldFollowAvailableLockedSoldFlow() {
        CinemaHall hall = new CinemaHall(
                List.of("A1"),
                Duration.ofMinutes(5)
        );

        assertEquals(
                SeatState.AVAILABLE,
                hall.getSeatState("A1")
        );

        boolean firstReservation =
                hall.reserveSeat("A1", "reservation-1");

        assertTrue(firstReservation);
        assertEquals(
                SeatState.LOCKED,
                hall.getSeatState("A1")
        );
        assertEquals(
                "reservation-1",
                hall.getReservationId("A1")
        );

        Instant expiration =
                hall.getLockExpiration("A1");

        assertNotNull(expiration);
        assertTrue(expiration.isAfter(Instant.now()));

        boolean secondReservation =
                hall.reserveSeat("A1", "reservation-2");

        assertFalse(secondReservation);

        boolean wrongOwnerConfirmation =
                hall.confirmSeat("A1", "reservation-2");

        assertFalse(wrongOwnerConfirmation);

        boolean correctOwnerConfirmation =
                hall.confirmSeat("A1", "reservation-1");

        assertTrue(correctOwnerConfirmation);
        assertEquals(
                SeatState.SOLD,
                hall.getSeatState("A1")
        );

        boolean reservationAfterSale =
                hall.reserveSeat("A1", "reservation-3");

        assertFalse(reservationAfterSale);
    }

    @Test
    void onlyReservationOwnerCanReleaseSeat() {
        CinemaHall hall = new CinemaHall(
                List.of("A1"),
                Duration.ofMinutes(5)
        );

        assertTrue(
                hall.reserveSeat("A1", "reservation-1")
        );

        assertFalse(
                hall.releaseSeat("A1", "reservation-2")
        );

        assertEquals(
                SeatState.LOCKED,
                hall.getSeatState("A1")
        );

        assertTrue(
                hall.releaseSeat("A1", "reservation-1")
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
}