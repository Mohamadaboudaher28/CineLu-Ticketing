package edu.lu.cinelu.booking.service;

import edu.lu.cinelu.booking.dto.ReservationRequest;
import edu.lu.cinelu.booking.dto.ReservationResponse;
import edu.lu.cinelu.booking.dto.ReservationStatus;
import edu.lu.cinelu.booking.executor.BookingExecutor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;

@Service
public final class BookingSubmissionService {

    private final CinemaHall cinemaHall;
    private final BookingExecutor bookingExecutor;
    private final SystemObservabilityService observability;
    private final long simulatedProcessingDelayMs;

    public BookingSubmissionService(
            CinemaHall cinemaHall,
            BookingExecutor bookingExecutor,
            SystemObservabilityService observability,
            @Value(
                    "${cinelu.booking.simulated-processing-delay-ms:0}"
            )
            long simulatedProcessingDelayMs
    ) {
        if (simulatedProcessingDelayMs < 0) {
            throw new IllegalArgumentException(
                    "Simulated processing delay cannot be negative."
            );
        }

        this.cinemaHall = Objects.requireNonNull(
                cinemaHall,
                "Cinema hall must not be null."
        );

        this.bookingExecutor = Objects.requireNonNull(
                bookingExecutor,
                "Booking executor must not be null."
        );

        this.observability = Objects.requireNonNull(
                observability,
                "Observability service must not be null."
        );

        this.simulatedProcessingDelayMs =
                simulatedProcessingDelayMs;
    }

    public CompletableFuture<ReservationResponse> reserve(
            ReservationRequest request
    ) {
        Objects.requireNonNull(
                request,
                "Reservation request must not be null."
        );

        final String screeningId;
        final List<String> seatIds;

        try {
            screeningId = normalizeScreeningId(
                    request.screeningId()
            );

            seatIds = normalizeSeatIds(
                    request.seatIds()
            );

        } catch (IllegalArgumentException exception) {
            return CompletableFuture.completedFuture(
                    new ReservationResponse(
                            ReservationStatus.INVALID_REQUEST,
                            request.screeningId(),
                            request.seatIds(),
                            null,
                            exception.getMessage(),
                            null,
                            Thread.currentThread().getName()
                    )
            );
        }

        String seatDescription =
                screeningId
                        + " | "
                        + String.join(", ", seatIds);

        long startNanoseconds =
                observability.startTimer();

        observability.recordBookingStarted(
                seatDescription
        );

        final CompletableFuture<ReservationResponse> future;

        try {
            future = bookingExecutor.submit(() -> {

                simulateProcessingDelay();

                String generatedReservationId =
                        UUID.randomUUID().toString();

                final boolean reserved;

                try {
                    reserved = cinemaHall.reserveSeats(
                            screeningId,
                            seatIds,
                            generatedReservationId
                    );

                } catch (IllegalArgumentException exception) {
                    return new ReservationResponse(
                            ReservationStatus.INVALID_REQUEST,
                            screeningId,
                            seatIds,
                            null,
                            exception.getMessage(),
                            null,
                            Thread.currentThread().getName()
                    );
                }

                if (!reserved) {
                    return new ReservationResponse(
                            ReservationStatus.ALREADY_RESERVED,
                            screeningId,
                            seatIds,
                            null,
                            "One or more selected seats "
                                    + "are no longer available.",
                            null,
                            Thread.currentThread().getName()
                    );
                }

                return new ReservationResponse(
                        ReservationStatus.RESERVED,
                        screeningId,
                        seatIds,
                        generatedReservationId,
                        seatIds.size()
                                + " seat(s) reserved successfully. "
                                + "Complete payment before expiration.",
                        cinemaHall.getReservationExpiration(
                                screeningId,
                                seatIds
                        ),
                        Thread.currentThread().getName()
                );
            });

        } catch (RejectedExecutionException exception) {

            observability.recordBookingRejected(
                    startNanoseconds,
                    seatDescription
            );

            return CompletableFuture.completedFuture(
                    new ReservationResponse(
                            ReservationStatus.SERVER_BUSY,
                            screeningId,
                            seatIds,
                            null,
                            "The booking service is busy. "
                                    + "Please try again shortly.",
                            null,
                            Thread.currentThread().getName()
                    )
            );
        }

        return future.whenComplete(
                (response, exception) -> {

                    if (exception != null) {
                        Throwable cause =
                                unwrap(exception);

                        if (cause instanceof
                                RejectedExecutionException) {

                            observability.recordBookingRejected(
                                    startNanoseconds,
                                    seatDescription
                            );

                        } else {
                            observability.recordBookingFailed(
                                    startNanoseconds,
                                    seatDescription,
                                    safeMessage(cause)
                            );
                        }

                        return;
                    }

                    switch (response.status()) {

                        case RESERVED ->
                                observability.recordBookingSucceeded(
                                        startNanoseconds,
                                        seatDescription,
                                        response.reservationId()
                                );

                        case SERVER_BUSY ->
                                observability.recordBookingRejected(
                                        startNanoseconds,
                                        seatDescription
                                );

                        default ->
                                observability.recordBookingFailed(
                                        startNanoseconds,
                                        seatDescription,
                                        response.message()
                                );
                    }
                }
        );
    }

    private String normalizeScreeningId(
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

    private List<String> normalizeSeatIds(
            List<String> requestedSeatIds
    ) {
        if (requestedSeatIds == null
                || requestedSeatIds.isEmpty()) {

            throw new IllegalArgumentException(
                    "Select at least one seat."
            );
        }

        if (requestedSeatIds.size() > 15) {
            throw new IllegalArgumentException(
                    "A maximum of 15 seats may be selected."
            );
        }

        Set<String> uniqueSeatIds =
                new HashSet<>();

        List<String> normalizedSeatIds =
                new ArrayList<>();

        for (String seatId : requestedSeatIds) {

            if (seatId == null
                    || seatId.isBlank()) {

                throw new IllegalArgumentException(
                        "Seat ID must not be empty."
                );
            }

            String normalized =
                    seatId.trim()
                            .toUpperCase(Locale.ROOT);

            if (!uniqueSeatIds.add(normalized)) {
                throw new IllegalArgumentException(
                        "Duplicate selected seat: "
                                + normalized
                );
            }

            normalizedSeatIds.add(normalized);
        }

        normalizedSeatIds.sort(
                String::compareTo
        );

        return List.copyOf(
                normalizedSeatIds
        );
    }

    private void simulateProcessingDelay() {

        if (simulatedProcessingDelayMs == 0) {
            return;
        }

        try {
            TimeUnit.MILLISECONDS.sleep(
                    simulatedProcessingDelayMs
            );

        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();

            throw new IllegalStateException(
                    "Booking processing was interrupted.",
                    exception
            );
        }
    }

    private Throwable unwrap(
            Throwable exception
    ) {
        Throwable current = exception;

        while (current.getCause() != null
                && current != current.getCause()) {

            current = current.getCause();
        }

        return current;
    }

    private String safeMessage(
            Throwable exception
    ) {
        if (exception.getMessage() == null
                || exception.getMessage().isBlank()) {

            return exception
                    .getClass()
                    .getSimpleName();
        }

        return exception.getMessage();
    }
}