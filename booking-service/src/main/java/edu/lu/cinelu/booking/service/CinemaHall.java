package edu.lu.cinelu.booking.service;

import edu.lu.cinelu.booking.domain.Seat;
import edu.lu.cinelu.booking.domain.SeatSnapshot;
import edu.lu.cinelu.booking.domain.SeatState;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class CinemaHall {

    private static final String DEFAULT_SCREENING_ID =
            "default";

    /*
     * Composite map key:
     *
     * screeningId::seatId
     *
     * Example:
     * last-horizon-1830::A1
     */
    private final ConcurrentHashMap<String, Seat> seats =
            new ConcurrentHashMap<>();

    private final Set<String> screeningIds;
    private final Duration reservationHoldDuration;

    /*
     * Compatibility constructor for existing tests.
     */
    public CinemaHall(
            Collection<String> seatIds,
            Duration reservationHoldDuration
    ) {
        this(
                List.of(DEFAULT_SCREENING_ID),
                seatIds,
                reservationHoldDuration
        );
    }

    public CinemaHall(
            Collection<String> configuredScreeningIds,
            Collection<String> configuredSeatIds,
            Duration reservationHoldDuration
    ) {
        Objects.requireNonNull(
                configuredScreeningIds,
                "Screening IDs must not be null."
        );

        Objects.requireNonNull(
                configuredSeatIds,
                "Seat IDs must not be null."
        );

        Objects.requireNonNull(
                reservationHoldDuration,
                "Reservation duration must not be null."
        );

        if (configuredScreeningIds.isEmpty()) {
            throw new IllegalArgumentException(
                    "At least one screening is required."
            );
        }

        if (configuredSeatIds.isEmpty()) {
            throw new IllegalArgumentException(
                    "The cinema hall must contain at least one seat."
            );
        }

        if (reservationHoldDuration.isZero()
                || reservationHoldDuration.isNegative()) {

            throw new IllegalArgumentException(
                    "Reservation duration must be positive."
            );
        }

        this.reservationHoldDuration =
                reservationHoldDuration;

        LinkedHashSet<String> normalizedScreenings =
                new LinkedHashSet<>();

        for (String screeningId :
                configuredScreeningIds) {

            String normalizedScreeningId =
                    normalizeScreeningId(
                            screeningId
                    );

            if (!normalizedScreenings.add(
                    normalizedScreeningId
            )) {
                throw new IllegalArgumentException(
                        "Duplicate screening ID: "
                                + normalizedScreeningId
                );
            }
        }

        this.screeningIds =
                Set.copyOf(normalizedScreenings);

        LinkedHashSet<String> normalizedSeatIds =
                new LinkedHashSet<>();

        for (String seatId : configuredSeatIds) {

            String normalizedSeatId =
                    normalizeSeatId(seatId);

            if (!normalizedSeatIds.add(
                    normalizedSeatId
            )) {
                throw new IllegalArgumentException(
                        "Duplicate seat ID: "
                                + normalizedSeatId
                );
            }
        }

        for (String screeningId : screeningIds) {

            for (String seatId : normalizedSeatIds) {

                String mapKey =
                        createSeatKey(
                                screeningId,
                                seatId
                        );

                Seat previousSeat =
                        seats.putIfAbsent(
                                mapKey,
                                new Seat(seatId)
                        );

                if (previousSeat != null) {
                    throw new IllegalStateException(
                            "Duplicate screening seat: "
                                    + mapKey
                    );
                }
            }
        }
    }

    /*
     * Existing single-screening methods remain
     * available for older tests.
     */

    public boolean reserveSeat(
            String seatId,
            String reservationId
    ) {
        return reserveSeats(
                DEFAULT_SCREENING_ID,
                List.of(seatId),
                reservationId
        );
    }

    public boolean reserveSeats(
            Collection<String> requestedSeatIds,
            String reservationId
    ) {
        return reserveSeats(
                DEFAULT_SCREENING_ID,
                requestedSeatIds,
                reservationId
        );
    }

    public boolean confirmSeat(
            String seatId,
            String reservationId
    ) {
        return confirmSeats(
                DEFAULT_SCREENING_ID,
                List.of(seatId),
                reservationId
        );
    }

    public boolean confirmSeats(
            Collection<String> requestedSeatIds,
            String reservationId
    ) {
        return confirmSeats(
                DEFAULT_SCREENING_ID,
                requestedSeatIds,
                reservationId
        );
    }

    public boolean releaseSeat(
            String seatId,
            String reservationId
    ) {
        return releaseSeats(
                DEFAULT_SCREENING_ID,
                List.of(seatId),
                reservationId
        );
    }

    public boolean releaseSeats(
            Collection<String> requestedSeatIds,
            String reservationId
    ) {
        return releaseSeats(
                DEFAULT_SCREENING_ID,
                requestedSeatIds,
                reservationId
        );
    }

    /*
     * Screening-aware methods.
     */

    public boolean reserveSeats(
            String screeningId,
            Collection<String> requestedSeatIds,
            String reservationId
    ) {
        validateReservationId(reservationId);

        List<Seat> requestedSeats =
                findAndSortSeats(
                        screeningId,
                        requestedSeatIds
                );

        Instant expirationTime =
                Instant.now().plus(
                        reservationHoldDuration
                );

        lockAll(requestedSeats);

        try {
            boolean allAvailable =
                    requestedSeats.stream()
                            .allMatch(
                                    Seat::isAvailableWhileLocked
                            );

            if (!allAvailable) {
                return false;
            }

            for (Seat seat : requestedSeats) {
                seat.reserveWhileLocked(
                        reservationId,
                        expirationTime
                );
            }

            return true;

        } finally {
            unlockAllReverse(requestedSeats);
        }
    }

    public boolean confirmSeats(
            String screeningId,
            Collection<String> requestedSeatIds,
            String reservationId
    ) {
        validateReservationId(reservationId);

        List<Seat> requestedSeats =
                findAndSortSeats(
                        screeningId,
                        requestedSeatIds
                );

        Instant currentTime =
                Instant.now();

        lockAll(requestedSeats);

        try {
            boolean allConfirmable =
                    requestedSeats.stream()
                            .allMatch(seat ->
                                    seat.canConfirmWhileLocked(
                                            reservationId,
                                            currentTime
                                    )
                            );

            if (!allConfirmable) {
                return false;
            }

            for (Seat seat : requestedSeats) {
                seat.confirmWhileLocked(
                        reservationId,
                        currentTime
                );
            }

            return true;

        } finally {
            unlockAllReverse(requestedSeats);
        }
    }

    public boolean releaseSeats(
            String screeningId,
            Collection<String> requestedSeatIds,
            String reservationId
    ) {
        validateReservationId(reservationId);

        List<Seat> requestedSeats =
                findAndSortSeats(
                        screeningId,
                        requestedSeatIds
                );

        lockAll(requestedSeats);

        try {
            boolean allOwnedAndLocked =
                    requestedSeats.stream()
                            .allMatch(seat ->
                                    seat.isLockedByWhileLocked(
                                            reservationId
                                    )
                            );

            if (!allOwnedAndLocked) {
                return false;
            }

            for (Seat seat : requestedSeats) {
                seat.releaseWhileLocked(
                        reservationId
                );
            }

            return true;

        } finally {
            unlockAllReverse(requestedSeats);
        }
    }

    public boolean reservationMatchesExactly(
            Collection<String> requestedSeatIds,
            String reservationId
    ) {
        return reservationMatchesExactly(
                DEFAULT_SCREENING_ID,
                requestedSeatIds,
                reservationId
        );
    }

    public boolean reservationMatchesExactly(
            String screeningId,
            Collection<String> requestedSeatIds,
            String reservationId
    ) {
        validateReservationId(reservationId);

        List<Seat> requestedSeats =
                findAndSortSeats(
                        screeningId,
                        requestedSeatIds
                );

        List<Seat> screeningSeats =
                allSeatsSorted(screeningId);

        lockAll(screeningSeats);

        try {
            Set<String> expectedSeatIds =
                    requestedSeats.stream()
                            .map(Seat::getSeatId)
                            .collect(
                                    java.util.stream.Collectors
                                            .toSet()
                            );

            Set<String> ownedSeatIds =
                    screeningSeats.stream()
                            .filter(seat ->
                                    seat.isOwnedByWhileLocked(
                                            reservationId
                                    )
                            )
                            .map(Seat::getSeatId)
                            .collect(
                                    java.util.stream.Collectors
                                            .toSet()
                            );

            return !ownedSeatIds.isEmpty()
                    && ownedSeatIds.equals(
                    expectedSeatIds
            );

        } finally {
            unlockAllReverse(screeningSeats);
        }
    }

    public boolean areSeatsLockedByReservation(
            Collection<String> requestedSeatIds,
            String reservationId
    ) {
        return areSeatsLockedByReservation(
                DEFAULT_SCREENING_ID,
                requestedSeatIds,
                reservationId
        );
    }

    public boolean areSeatsLockedByReservation(
            String screeningId,
            Collection<String> requestedSeatIds,
            String reservationId
    ) {
        validateReservationId(reservationId);

        List<Seat> requestedSeats =
                findAndSortSeats(
                        screeningId,
                        requestedSeatIds
                );

        lockAll(requestedSeats);

        try {
            return requestedSeats.stream()
                    .allMatch(seat ->
                            seat.isLockedByWhileLocked(
                                    reservationId
                            )
                    );

        } finally {
            unlockAllReverse(requestedSeats);
        }
    }

    public boolean areSeatsSoldByReservation(
            Collection<String> requestedSeatIds,
            String reservationId
    ) {
        return areSeatsSoldByReservation(
                DEFAULT_SCREENING_ID,
                requestedSeatIds,
                reservationId
        );
    }

    public boolean areSeatsSoldByReservation(
            String screeningId,
            Collection<String> requestedSeatIds,
            String reservationId
    ) {
        validateReservationId(reservationId);

        List<Seat> requestedSeats =
                findAndSortSeats(
                        screeningId,
                        requestedSeatIds
                );

        lockAll(requestedSeats);

        try {
            return requestedSeats.stream()
                    .allMatch(seat ->
                            seat.isSoldByWhileLocked(
                                    reservationId
                            )
                    );

        } finally {
            unlockAllReverse(requestedSeats);
        }
    }

    public Instant getReservationExpiration(
            Collection<String> requestedSeatIds
    ) {
        return getReservationExpiration(
                DEFAULT_SCREENING_ID,
                requestedSeatIds
        );
    }

    public Instant getReservationExpiration(
            String screeningId,
            Collection<String> requestedSeatIds
    ) {
        List<Seat> requestedSeats =
                findAndSortSeats(
                        screeningId,
                        requestedSeatIds
                );

        lockAll(requestedSeats);

        try {
            return requestedSeats.stream()
                    .map(
                            Seat::getLockExpiresAtWhileLocked
                    )
                    .filter(Objects::nonNull)
                    .min(Comparator.naturalOrder())
                    .orElse(null);

        } finally {
            unlockAllReverse(requestedSeats);
        }
    }

    /*
     * Cleanup scans all screenings.
     */
    public int releaseExpiredSeats(
            Instant currentTime
    ) {
        Objects.requireNonNull(
                currentTime,
                "Current time must not be null."
        );

        List<Seat> allSeats =
                allSeatsSorted();

        lockAll(allSeats);

        try {
            Set<String> expiredReservationIds =
                    new HashSet<>();

            for (Seat seat : allSeats) {

                if (seat.isExpiredWhileLocked(
                        currentTime
                )) {
                    expiredReservationIds.add(
                            seat.getReservationIdWhileLocked()
                    );
                }
            }

            if (expiredReservationIds.isEmpty()) {
                return 0;
            }

            int releasedSeatCount = 0;

            for (Seat seat : allSeats) {

                String currentReservationId =
                        seat.getReservationIdWhileLocked();

                if (currentReservationId != null
                        && expiredReservationIds.contains(
                        currentReservationId
                )
                        && seat.isLockedByWhileLocked(
                        currentReservationId
                )) {

                    seat.releaseWhileLocked(
                            currentReservationId
                    );

                    releasedSeatCount++;
                }
            }

            return releasedSeatCount;

        } finally {
            unlockAllReverse(allSeats);
        }
    }

    public SeatState getSeatState(
            String seatId
    ) {
        return getSeatState(
                DEFAULT_SCREENING_ID,
                seatId
        );
    }

    public SeatState getSeatState(
            String screeningId,
            String seatId
    ) {
        return findSeat(
                screeningId,
                seatId
        ).getState();
    }

    public String getReservationId(
            String seatId
    ) {
        return getReservationId(
                DEFAULT_SCREENING_ID,
                seatId
        );
    }

    public String getReservationId(
            String screeningId,
            String seatId
    ) {
        return findSeat(
                screeningId,
                seatId
        ).getReservationId();
    }

    public Instant getLockExpiration(
            String seatId
    ) {
        return getLockExpiration(
                DEFAULT_SCREENING_ID,
                seatId
        );
    }

    public Instant getLockExpiration(
            String screeningId,
            String seatId
    ) {
        return findSeat(
                screeningId,
                seatId
        ).getLockExpiresAt();
    }

    public int getSeatCount() {
        return seats.size();
    }

    public List<SeatSnapshot> getAllSeats() {
        return getAllSeats(
                DEFAULT_SCREENING_ID
        );
    }

    public List<SeatSnapshot> getAllSeats(
            String screeningId
    ) {
        String normalizedScreeningId =
                validateKnownScreening(
                        screeningId
                );

        String prefix =
                normalizedScreeningId + "::";

        return seats.entrySet()
                .stream()
                .filter(entry ->
                        entry.getKey()
                                .startsWith(prefix)
                )
                .map(Map.Entry::getValue)
                .map(Seat::snapshot)
                .sorted(
                        Comparator.comparing(
                                SeatSnapshot::seatId
                        )
                )
                .toList();
    }

    private List<Seat> findAndSortSeats(
            String screeningId,
            Collection<String> requestedSeatIds
    ) {
        String normalizedScreeningId =
                validateKnownScreening(
                        screeningId
                );

        Objects.requireNonNull(
                requestedSeatIds,
                "Seat IDs must not be null."
        );

        if (requestedSeatIds.isEmpty()) {
            throw new IllegalArgumentException(
                    "At least one seat is required."
            );
        }

        Set<String> uniqueSeatIds =
                new HashSet<>();

        for (String seatId : requestedSeatIds) {

            String normalizedSeatId =
                    normalizeSeatId(seatId);

            if (!uniqueSeatIds.add(
                    normalizedSeatId
            )) {
                throw new IllegalArgumentException(
                        "Duplicate requested seat: "
                                + normalizedSeatId
                );
            }
        }

        return uniqueSeatIds.stream()
                .sorted()
                .map(seatId ->
                        findSeat(
                                normalizedScreeningId,
                                seatId
                        )
                )
                .toList();
    }

    private List<Seat> allSeatsSorted(
            String screeningId
    ) {
        String normalizedScreeningId =
                validateKnownScreening(
                        screeningId
                );

        String prefix =
                normalizedScreeningId + "::";

        return seats.entrySet()
                .stream()
                .filter(entry ->
                        entry.getKey()
                                .startsWith(prefix)
                )
                .sorted(
                        Map.Entry.comparingByKey()
                )
                .map(Map.Entry::getValue)
                .toList();
    }

    private List<Seat> allSeatsSorted() {
        return seats.entrySet()
                .stream()
                .sorted(
                        Map.Entry.comparingByKey()
                )
                .map(Map.Entry::getValue)
                .toList();
    }

    private void lockAll(
            List<Seat> requestedSeats
    ) {
        for (Seat seat : requestedSeats) {
            seat.lockForTransaction();
        }
    }

    private void unlockAllReverse(
            List<Seat> requestedSeats
    ) {
        List<Seat> reverse =
                new ArrayList<>(
                        requestedSeats
                );

        for (int index = reverse.size() - 1;
             index >= 0;
             index--) {

            reverse.get(index)
                    .unlockForTransaction();
        }
    }

    private Seat findSeat(
            String screeningId,
            String seatId
    ) {
        String normalizedScreeningId =
                validateKnownScreening(
                        screeningId
                );

        String normalizedSeatId =
                normalizeSeatId(seatId);

        Seat seat = seats.get(
                createSeatKey(
                        normalizedScreeningId,
                        normalizedSeatId
                )
        );

        if (seat == null) {
            throw new IllegalArgumentException(
                    "Unknown seat "
                            + normalizedSeatId
                            + " for screening "
                            + normalizedScreeningId
            );
        }

        return seat;
    }

    private String validateKnownScreening(
            String screeningId
    ) {
        String normalized =
                normalizeScreeningId(
                        screeningId
                );

        if (!screeningIds.contains(normalized)) {
            throw new IllegalArgumentException(
                    "Unknown screening: "
                            + normalized
            );
        }

        return normalized;
    }

    private static String createSeatKey(
            String screeningId,
            String seatId
    ) {
        return screeningId
                + "::"
                + seatId;
    }

    private static String normalizeScreeningId(
            String screeningId
    ) {
        if (screeningId == null
                || screeningId.isBlank()) {

            throw new IllegalArgumentException(
                    "Screening ID must not be empty."
            );
        }

        return screeningId
                .trim()
                .toLowerCase(Locale.ROOT);
    }

    private static String normalizeSeatId(
            String seatId
    ) {
        if (seatId == null
                || seatId.isBlank()) {

            throw new IllegalArgumentException(
                    "Seat ID must not be empty."
            );
        }

        return seatId
                .trim()
                .toUpperCase(Locale.ROOT);
    }

    private void validateReservationId(
            String reservationId
    ) {
        if (reservationId == null
                || reservationId.isBlank()) {

            throw new IllegalArgumentException(
                    "Reservation ID must not be empty."
            );
        }
    }
}