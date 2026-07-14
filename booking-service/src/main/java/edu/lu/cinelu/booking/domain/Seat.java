package edu.lu.cinelu.booking.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.concurrent.locks.ReentrantLock;

public final class Seat {

    private final String seatId;

    private final ReentrantLock lock =
            new ReentrantLock();

    private SeatState state;
    private String reservationId;
    private Instant lockExpiresAt;

    public Seat(String seatId) {
        if (seatId == null || seatId.isBlank()) {
            throw new IllegalArgumentException(
                    "Seat ID must not be empty."
            );
        }

        this.seatId = seatId;
        this.state = SeatState.AVAILABLE;
    }

    public String getSeatId() {
        return seatId;
    }

    public SeatState getState() {
        lock.lock();

        try {
            return state;
        } finally {
            lock.unlock();
        }
    }

    public String getReservationId() {
        lock.lock();

        try {
            return reservationId;
        } finally {
            lock.unlock();
        }
    }

    public Instant getLockExpiresAt() {
        lock.lock();

        try {
            return lockExpiresAt;
        } finally {
            lock.unlock();
        }
    }

    /*
     * Compatibility method for existing single-seat tests.
     */
    public boolean tryLockForReservation(
            String newReservationId,
            Instant expiresAt
    ) {
        validateReservationId(newReservationId);

        Objects.requireNonNull(
                expiresAt,
                "Expiration time must not be null."
        );

        lock.lock();

        try {
            if (state != SeatState.AVAILABLE) {
                return false;
            }

            reserveWhileLocked(
                    newReservationId,
                    expiresAt
            );

            return true;
        } finally {
            lock.unlock();
        }
    }

    /*
     * Compatibility method for existing single-seat tests.
     */
    public boolean confirmSale(
            String expectedReservationId,
            Instant currentTime
    ) {
        validateReservationId(
                expectedReservationId
        );

        Objects.requireNonNull(
                currentTime,
                "Current time must not be null."
        );

        lock.lock();

        try {
            if (!canConfirmWhileLocked(
                    expectedReservationId,
                    currentTime
            )) {
                return false;
            }

            confirmWhileLocked(
                    expectedReservationId,
                    currentTime
            );

            return true;
        } finally {
            lock.unlock();
        }
    }

    /*
     * Compatibility method for existing single-seat tests.
     */
    public boolean releaseReservation(
            String expectedReservationId
    ) {
        validateReservationId(
                expectedReservationId
        );

        lock.lock();

        try {
            if (!isLockedByWhileLocked(
                    expectedReservationId
            )) {
                return false;
            }

            releaseWhileLocked(
                    expectedReservationId
            );

            return true;
        } finally {
            lock.unlock();
        }
    }

    public boolean releaseIfExpired(
            Instant currentTime
    ) {
        Objects.requireNonNull(
                currentTime,
                "Current time must not be null."
        );

        lock.lock();

        try {
            if (!isExpiredWhileLocked(currentTime)) {
                return false;
            }

            clearReservation();

            return true;
        } finally {
            lock.unlock();
        }
    }

    public SeatSnapshot snapshot() {
        lock.lock();

        try {
            return new SeatSnapshot(
                    seatId,
                    state,
                    lockExpiresAt
            );
        } finally {
            lock.unlock();
        }
    }

    /*
     * Multi-seat transaction methods.
     *
     * CinemaHall acquires every requested seat lock
     * in alphabetical order before calling them.
     */

    public void lockForTransaction() {
        lock.lock();
    }

    public void unlockForTransaction() {
        requireTransactionLock();
        lock.unlock();
    }

    public boolean isAvailableWhileLocked() {
        requireTransactionLock();

        return state == SeatState.AVAILABLE;
    }

    public boolean isLockedByWhileLocked(
            String expectedReservationId
    ) {
        requireTransactionLock();

        return state == SeatState.LOCKED
                && expectedReservationId.equals(
                reservationId
        );
    }

    public boolean isOwnedByWhileLocked(
            String expectedReservationId
    ) {
        requireTransactionLock();

        return expectedReservationId.equals(
                reservationId
        )
                && (
                state == SeatState.LOCKED
                        || state == SeatState.SOLD
        );
    }

    public boolean isSoldByWhileLocked(
            String expectedReservationId
    ) {
        requireTransactionLock();

        return state == SeatState.SOLD
                && expectedReservationId.equals(
                reservationId
        );
    }

    public boolean isExpiredWhileLocked(
            Instant currentTime
    ) {
        requireTransactionLock();

        return state == SeatState.LOCKED
                && lockExpiresAt != null
                && !lockExpiresAt.isAfter(currentTime);
    }

    public boolean canConfirmWhileLocked(
            String expectedReservationId,
            Instant currentTime
    ) {
        requireTransactionLock();

        return state == SeatState.LOCKED
                && expectedReservationId.equals(
                reservationId
        )
                && lockExpiresAt != null
                && lockExpiresAt.isAfter(currentTime);
    }

    public String getReservationIdWhileLocked() {
        requireTransactionLock();

        return reservationId;
    }

    public Instant getLockExpiresAtWhileLocked() {
        requireTransactionLock();

        return lockExpiresAt;
    }

    public void reserveWhileLocked(
            String newReservationId,
            Instant expiresAt
    ) {
        requireTransactionLock();

        validateReservationId(
                newReservationId
        );

        Objects.requireNonNull(
                expiresAt,
                "Expiration time must not be null."
        );

        if (!expiresAt.isAfter(Instant.now())) {
            throw new IllegalArgumentException(
                    "Expiration time must be in the future."
            );
        }

        if (state != SeatState.AVAILABLE) {
            throw new IllegalStateException(
                    "Seat " + seatId
                            + " is not available."
            );
        }

        state = SeatState.LOCKED;
        reservationId = newReservationId;
        lockExpiresAt = expiresAt;
    }

    public void confirmWhileLocked(
            String expectedReservationId,
            Instant currentTime
    ) {
        requireTransactionLock();

        if (!canConfirmWhileLocked(
                expectedReservationId,
                currentTime
        )) {
            throw new IllegalStateException(
                    "Seat " + seatId
                            + " cannot be confirmed."
            );
        }

        state = SeatState.SOLD;
        lockExpiresAt = null;
    }

    public void releaseWhileLocked(
            String expectedReservationId
    ) {
        requireTransactionLock();

        if (!isLockedByWhileLocked(
                expectedReservationId
        )) {
            throw new IllegalStateException(
                    "Seat " + seatId
                            + " is not owned by this reservation."
            );
        }

        clearReservation();
    }

    private void validateReservationId(
            String value
    ) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(
                    "Reservation ID must not be empty."
            );
        }
    }

    private void requireTransactionLock() {
        if (!lock.isHeldByCurrentThread()) {
            throw new IllegalStateException(
                    "Seat transaction lock is not held."
            );
        }
    }

    private void clearReservation() {
        state = SeatState.AVAILABLE;
        reservationId = null;
        lockExpiresAt = null;
    }
}