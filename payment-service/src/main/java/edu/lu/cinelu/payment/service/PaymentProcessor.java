package edu.lu.cinelu.payment.service;

import edu.lu.cinelu.payment.dto.PaymentRequest;
import edu.lu.cinelu.payment.dto.PaymentResponse;
import edu.lu.cinelu.payment.dto.PaymentStatus;
import edu.lu.cinelu.payment.exception.IdempotencyConflictException;
import edu.lu.cinelu.payment.failure.PaymentFailureInjector;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

@Service
public final class PaymentProcessor {

    private final ConcurrentHashMap<String, PaymentOperation>
            operationsByIdempotencyKey =
            new ConcurrentHashMap<>();

    private final PaymentFailureInjector failureInjector;

    public PaymentProcessor(
            PaymentFailureInjector failureInjector
    ) {
        this.failureInjector = failureInjector;
    }

    public PaymentResponse process(PaymentRequest request) {

        Objects.requireNonNull(
                request,
                "Payment request must not be null."
        );

        PaymentOperation newOperation =
                new PaymentOperation(
                        request,
                        new CompletableFuture<>()
                );

        PaymentOperation existingOperation =
                operationsByIdempotencyKey.putIfAbsent(
                        request.idempotencyKey(),
                        newOperation
                );

        if (existingOperation != null) {

            if (!representsSamePayment(
                    existingOperation.originalRequest(),
                    request
            )) {
                throw new IdempotencyConflictException(
                        "The idempotency key was already used "
                                + "for a different payment."
                );
            }

            PaymentResponse originalResponse =
                    existingOperation.result().join();

            return createReplayResponse(
                    originalResponse,
                    request.traceId()
            );
        }

        try {
            PaymentResponse response =
                    executePayment(request);

            newOperation.result().complete(response);

            return response;

        } catch (RuntimeException exception) {

            newOperation.result()
                    .completeExceptionally(exception);

            operationsByIdempotencyKey.remove(
                    request.idempotencyKey(),
                    newOperation
            );

            throw exception;
        }
    }

    private PaymentResponse executePayment(
            PaymentRequest request
    ) {
        /*
         * The request already owns its idempotency key
         * before delay or failure is injected.
         */
        failureInjector.beforeProcessing();

        String transactionId =
                UUID.randomUUID().toString();

        BigDecimal normalizedAmount =
                request.amount().setScale(
                        2,
                        RoundingMode.HALF_UP
                );

        String normalizedCurrency =
                request.currency()
                        .trim()
                        .toUpperCase(Locale.ROOT);

        String normalizedPaymentMethod =
                request.paymentMethod()
                        .trim()
                        .toUpperCase(Locale.ROOT);

        PaymentStatus status =
                request.cardLast4().equals("0000")
                        ? PaymentStatus.DECLINED
                        : PaymentStatus.APPROVED;

        String message =
                status == PaymentStatus.APPROVED
                        ? "Payment approved successfully."
                        : "Payment declined by the simulated issuer.";

        return new PaymentResponse(
                status,
                transactionId,
                request.reservationId(),
                normalizedAmount,
                normalizedCurrency,
                normalizedPaymentMethod,
                request.cardLast4(),
                request.idempotencyKey(),
                request.traceId(),
                false,
                Instant.now(),
                message
        );
    }

    private PaymentResponse createReplayResponse(
            PaymentResponse original,
            String currentTraceId
    ) {
        return new PaymentResponse(
                original.status(),
                original.transactionId(),
                original.reservationId(),
                original.amount(),
                original.currency(),
                original.paymentMethod(),
                original.cardLast4(),
                original.idempotencyKey(),
                currentTraceId,
                true,
                original.processedAt(),
                "Duplicate request detected. "
                        + "The original payment result was returned."
        );
    }

    private boolean representsSamePayment(
            PaymentRequest original,
            PaymentRequest retry
    ) {
        return original.reservationId()
                .equals(retry.reservationId())

                && original.customerName()
                .equals(retry.customerName())

                && original.amount()
                .compareTo(retry.amount()) == 0

                && original.currency()
                .equalsIgnoreCase(retry.currency())

                && original.paymentMethod()
                .equalsIgnoreCase(retry.paymentMethod())

                && original.cardLast4()
                .equals(retry.cardLast4());
    }

    public int getStoredPaymentCount() {
        return operationsByIdempotencyKey.size();
    }

    private record PaymentOperation(
            PaymentRequest originalRequest,
            CompletableFuture<PaymentResponse> result
    ) {
    }
}