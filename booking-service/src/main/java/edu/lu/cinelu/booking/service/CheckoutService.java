package edu.lu.cinelu.booking.service;

import edu.lu.cinelu.booking.dto.CheckoutRequest;
import edu.lu.cinelu.booking.dto.CheckoutResponse;
import edu.lu.cinelu.booking.dto.CheckoutStatus;
import edu.lu.cinelu.booking.payment.PaymentClient;
import edu.lu.cinelu.booking.payment.PaymentGatewayRequest;
import edu.lu.cinelu.booking.payment.PaymentGatewayResponse;
import edu.lu.cinelu.booking.payment.RemotePaymentStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

@Service
public final class CheckoutService {

    private final CinemaHall cinemaHall;
    private final PaymentClient paymentClient;
    private final SystemObservabilityService observability;

    private final ConcurrentHashMap<String, String>
            paymentKeysByReservation =
            new ConcurrentHashMap<>();

    private final ConcurrentHashMap<String, CheckoutResponse>
            completedCheckouts =
            new ConcurrentHashMap<>();

    private final BigDecimal ticketPrice;
    private final String currency;

    public CheckoutService(
            CinemaHall cinemaHall,
            PaymentClient paymentClient,
            SystemObservabilityService observability,
            @Value("${cinelu.ticket.price:10.00}")
            String configuredTicketPrice,
            @Value("${cinelu.ticket.currency:USD}")
            String configuredCurrency
    ) {
        this.cinemaHall = Objects.requireNonNull(
                cinemaHall,
                "Cinema hall must not be null."
        );

        this.paymentClient = Objects.requireNonNull(
                paymentClient,
                "Payment client must not be null."
        );

        this.observability = Objects.requireNonNull(
                observability,
                "Observability service must not be null."
        );

        this.ticketPrice =
                new BigDecimal(
                        configuredTicketPrice
                ).setScale(
                        2,
                        RoundingMode.HALF_UP
                );

        if (ticketPrice.signum() <= 0) {
            throw new IllegalArgumentException(
                    "Ticket price must be positive."
            );
        }

        if (configuredCurrency == null
                || configuredCurrency.isBlank()) {

            throw new IllegalArgumentException(
                    "Ticket currency must not be empty."
            );
        }

        this.currency =
                configuredCurrency
                        .trim()
                        .toUpperCase(Locale.ROOT);
    }

    public CompletableFuture<CheckoutResponse> checkout(
            CheckoutRequest request
    ) {
        Objects.requireNonNull(
                request,
                "Checkout request must not be null."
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

            String safeScreeningId =
                    request.screeningId() == null
                            ? "unknown"
                            : request.screeningId();

            return CompletableFuture.completedFuture(
                    invalidReservationResponse(
                            request,
                            safeScreeningId,
                            List.of(),
                            UUID.randomUUID().toString(),
                            BigDecimal.ZERO,
                            exception.getMessage()
                    )
            );
        }

        BigDecimal totalAmount =
                ticketPrice.multiply(
                        BigDecimal.valueOf(
                                seatIds.size()
                        )
                ).setScale(
                        2,
                        RoundingMode.HALF_UP
                );

        long startNanoseconds =
                observability.startTimer();

        String traceId =
                UUID.randomUUID().toString();

        observability.recordCheckoutStarted(
                request.reservationId(),
                traceId
        );

        CheckoutResponse previousResult =
                completedCheckouts.get(
                        request.reservationId()
                );

        if (previousResult != null) {

            boolean sameScreening =
                    previousResult.screeningId()
                            .equals(screeningId);

            if (!sameScreening
                    || !sameSeatSelection(
                    previousResult.seatIds(),
                    seatIds
            )) {
                return CompletableFuture.completedFuture(
                        invalidReservationResponse(
                                request,
                                screeningId,
                                seatIds,
                                traceId,
                                totalAmount,
                                "This reservation belongs "
                                        + "to a different screening "
                                        + "or seat group."
                        )
                );
            }

            observability.recordEvent(
                    "CHECKOUT_REPLAY",
                    request.reservationId(),
                    traceId,
                    "The original confirmed checkout was returned."
            );

            return CompletableFuture.completedFuture(
                    createReplayResponse(
                            previousResult,
                            traceId
                    )
            );
        }

        CheckoutResponse invalidReservation =
                validateReservation(
                        request,
                        screeningId,
                        seatIds,
                        traceId,
                        totalAmount
                );

        if (invalidReservation != null) {

            observability.recordEvent(
                    "INVALID_RESERVATION",
                    request.reservationId(),
                    traceId,
                    invalidReservation.message()
            );

            return CompletableFuture.completedFuture(
                    invalidReservation
            );
        }

        String idempotencyKey =
                paymentKeysByReservation
                        .computeIfAbsent(
                                request.reservationId(),
                                ignored ->
                                        UUID.randomUUID()
                                                .toString()
                        );

        PaymentGatewayRequest paymentRequest =
                new PaymentGatewayRequest(
                        request.reservationId(),
                        request.customerName(),
                        totalAmount,
                        currency,
                        request.paymentMethod(),
                        request.cardLast4(),
                        idempotencyKey,
                        traceId
                );

        return paymentClient
                .processPayment(paymentRequest)
                .handle((paymentResponse, exception) -> {

                    if (exception != null) {

                        String message =
                                "Payment service is unavailable. "
                                        + "Your seats remain "
                                        + "temporarily reserved.";

                        observability.recordPaymentUnavailable(
                                startNanoseconds,
                                request.reservationId(),
                                traceId,
                                message
                        );

                        return new CheckoutResponse(
                                CheckoutStatus
                                        .PAYMENT_SERVICE_UNAVAILABLE,
                                screeningId,
                                seatIds,
                                request.reservationId(),
                                null,
                                totalAmount,
                                currency,
                                paymentDisplay(request),
                                traceId,
                                false,
                                Instant.now(),
                                message
                        );
                    }

                    return handlePaymentResult(
                            request,
                            screeningId,
                            seatIds,
                            totalAmount,
                            paymentResponse,
                            traceId,
                            startNanoseconds
                    );
                });
    }

    private CheckoutResponse validateReservation(
            CheckoutRequest request,
            String screeningId,
            List<String> seatIds,
            String traceId,
            BigDecimal totalAmount
    ) {
        try {
            boolean exactReservation =
                    cinemaHall.reservationMatchesExactly(
                            screeningId,
                            seatIds,
                            request.reservationId()
                    );

            if (!exactReservation) {
                return invalidReservationResponse(
                        request,
                        screeningId,
                        seatIds,
                        traceId,
                        totalAmount,
                        "The submitted screening and seats "
                                + "do not match this reservation."
                );
            }

            boolean currentlyLocked =
                    cinemaHall.areSeatsLockedByReservation(
                            screeningId,
                            seatIds,
                            request.reservationId()
                    );

            boolean alreadySold =
                    cinemaHall.areSeatsSoldByReservation(
                            screeningId,
                            seatIds,
                            request.reservationId()
                    );

            if (!currentlyLocked && !alreadySold) {
                return invalidReservationResponse(
                        request,
                        screeningId,
                        seatIds,
                        traceId,
                        totalAmount,
                        "The reservation is no longer active."
                );
            }

            return null;

        } catch (IllegalArgumentException exception) {
            return invalidReservationResponse(
                    request,
                    screeningId,
                    seatIds,
                    traceId,
                    totalAmount,
                    exception.getMessage()
            );
        }
    }

    private CheckoutResponse handlePaymentResult(
            CheckoutRequest request,
            String screeningId,
            List<String> seatIds,
            BigDecimal totalAmount,
            PaymentGatewayResponse payment,
            String traceId,
            long startNanoseconds
    ) {
        if (payment.status()
                == RemotePaymentStatus.APPROVED) {

            boolean confirmed =
                    cinemaHall.confirmSeats(
                            screeningId,
                            seatIds,
                            request.reservationId()
                    );

            boolean alreadyConfirmed =
                    cinemaHall.areSeatsSoldByReservation(
                            screeningId,
                            seatIds,
                            request.reservationId()
                    );

            if (!confirmed && !alreadyConfirmed) {

                observability.recordEvent(
                        "CONFIRMATION_FAILED",
                        request.reservationId(),
                        traceId,
                        "Payment was approved, but the "
                                + "seat group could not be "
                                + "changed to SOLD."
                );

                return new CheckoutResponse(
                        CheckoutStatus.CONFIRMATION_FAILED,
                        screeningId,
                        seatIds,
                        request.reservationId(),
                        payment.transactionId(),
                        totalAmount,
                        currency,
                        paymentDisplay(request),
                        traceId,
                        payment.idempotentReplay(),
                        payment.processedAt(),
                        "Payment was approved, but "
                                + "the seats could not be confirmed."
                );
            }

            CheckoutResponse confirmedResponse =
                    new CheckoutResponse(
                            CheckoutStatus.BOOKING_CONFIRMED,
                            screeningId,
                            seatIds,
                            request.reservationId(),
                            payment.transactionId(),
                            totalAmount,
                            currency,
                            paymentDisplay(request),
                            traceId,
                            payment.idempotentReplay(),
                            payment.processedAt(),
                            seatIds.size()
                                    + " cinema ticket(s) confirmed."
                    );

            CheckoutResponse existing =
                    completedCheckouts.putIfAbsent(
                            request.reservationId(),
                            confirmedResponse
                    );

            if (existing != null) {

                observability.recordEvent(
                        "CHECKOUT_REPLAY",
                        request.reservationId(),
                        traceId,
                        "A concurrent duplicate checkout "
                                + "returned the original confirmation."
                );

                return createReplayResponse(
                        existing,
                        traceId
                );
            }

            observability.recordCheckoutConfirmed(
                    startNanoseconds,
                    request.reservationId(),
                    traceId,
                    payment.transactionId()
            );

            return confirmedResponse;
        }

        if (payment.status()
                == RemotePaymentStatus.DECLINED) {

            cinemaHall.releaseSeats(
                    screeningId,
                    seatIds,
                    request.reservationId()
            );

            if (!payment.idempotentReplay()) {
                observability.recordPaymentDeclined(
                        startNanoseconds,
                        request.reservationId(),
                        traceId
                );
            }

            return new CheckoutResponse(
                    CheckoutStatus.PAYMENT_DECLINED,
                    screeningId,
                    seatIds,
                    request.reservationId(),
                    payment.transactionId(),
                    totalAmount,
                    currency,
                    paymentDisplay(request),
                    traceId,
                    payment.idempotentReplay(),
                    payment.processedAt(),
                    "Payment was declined. "
                            + "All selected seats were released."
            );
        }

        String message =
                "Payment could not be completed. "
                        + "Your seats remain temporarily reserved.";

        observability.recordPaymentUnavailable(
                startNanoseconds,
                request.reservationId(),
                traceId,
                message
        );

        return new CheckoutResponse(
                CheckoutStatus.PAYMENT_SERVICE_UNAVAILABLE,
                screeningId,
                seatIds,
                request.reservationId(),
                payment.transactionId(),
                totalAmount,
                currency,
                paymentDisplay(request),
                traceId,
                payment.idempotentReplay(),
                payment.processedAt(),
                message
        );
    }

    private CheckoutResponse invalidReservationResponse(
            CheckoutRequest request,
            String screeningId,
            List<String> seatIds,
            String traceId,
            BigDecimal totalAmount,
            String message
    ) {
        return new CheckoutResponse(
                CheckoutStatus.INVALID_RESERVATION,
                screeningId,
                seatIds,
                request.reservationId(),
                null,
                totalAmount,
                currency,
                paymentDisplay(request),
                traceId,
                false,
                Instant.now(),
                message
        );
    }

    private CheckoutResponse createReplayResponse(
            CheckoutResponse original,
            String currentTraceId
    ) {
        return new CheckoutResponse(
                original.status(),
                original.screeningId(),
                original.seatIds(),
                original.reservationId(),
                original.transactionId(),
                original.amount(),
                original.currency(),
                original.paymentDisplay(),
                currentTraceId,
                true,
                original.processedAt(),
                "Duplicate checkout detected. "
                        + "The original ticket confirmation was returned."
        );
    }

    private String paymentDisplay(
            CheckoutRequest request
    ) {
        return request.paymentMethod()
                .trim()
                .toUpperCase(Locale.ROOT)
                + " ending in "
                + request.cardLast4();
    }

    private boolean sameSeatSelection(
            List<String> first,
            List<String> second
    ) {
        return new HashSet<>(first)
                .equals(
                        new HashSet<>(second)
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
}