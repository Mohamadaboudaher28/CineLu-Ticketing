package edu.lu.cinelu.booking.payment;

import edu.lu.cinelu.booking.service.SystemObservabilityService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

@Component
public final class PaymentClient {

    private static final Logger LOGGER =
            LoggerFactory.getLogger(PaymentClient.class);

    /*
     * First request plus one retry.
     */
    private static final int MAX_ATTEMPTS = 2;

    /*
     * Each HTTP attempt has a two-second timeout.
     */
    private static final Duration REQUEST_TIMEOUT =
            Duration.ofSeconds(2);

    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final SystemObservabilityService observability;
    private final URI paymentEndpoint;

    public PaymentClient(
            ObjectMapper objectMapper,
            SystemObservabilityService observability,
            @Value(
                    "${cinelu.payment.base-url:http://localhost:8083}"
            )
            String paymentBaseUrl
    ) {
        this.objectMapper = Objects.requireNonNull(
                objectMapper,
                "ObjectMapper must not be null."
        );

        this.observability = Objects.requireNonNull(
                observability,
                "Observability service must not be null."
        );

        if (paymentBaseUrl == null
                || paymentBaseUrl.isBlank()) {

            throw new IllegalArgumentException(
                    "Payment service URL must not be empty."
            );
        }

        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(REQUEST_TIMEOUT)
                .build();

        String normalizedBaseUrl =
                removeTrailingSlash(paymentBaseUrl);

        this.paymentEndpoint = URI.create(
                normalizedBaseUrl
                        + "/api/payments/process"
        );
    }

    public CompletableFuture<PaymentGatewayResponse>
    processPayment(
            PaymentGatewayRequest paymentRequest
    ) {
        Objects.requireNonNull(
                paymentRequest,
                "Payment request must not be null."
        );

        return attemptPayment(
                paymentRequest,
                1
        );
    }

    private CompletableFuture<PaymentGatewayResponse>
    attemptPayment(
            PaymentGatewayRequest paymentRequest,
            int attemptNumber
    ) {
        LOGGER.info(
                "Calling payment service. traceId={}, attempt={}",
                paymentRequest.traceId(),
                attemptNumber
        );

        return sendOnce(paymentRequest)
                .handle((response, exception) -> {

                    if (exception == null) {
                        LOGGER.info(
                                "Payment service responded. "
                                        + "traceId={}, attempt={}, status={}",
                                paymentRequest.traceId(),
                                attemptNumber,
                                response.status()
                        );

                        return CompletableFuture
                                .completedFuture(response);
                    }

                    Throwable cause =
                            unwrap(exception);

                    if (cause instanceof HttpTimeoutException) {
                        observability.recordPaymentTimeout(
                                paymentRequest.reservationId(),
                                paymentRequest.traceId()
                        );
                    }

                    boolean retryAllowed =
                            attemptNumber < MAX_ATTEMPTS
                                    && isRetryable(cause);

                    if (retryAllowed) {
                        int nextAttempt =
                                attemptNumber + 1;

                        observability.recordPaymentRetry(
                                paymentRequest.reservationId(),
                                paymentRequest.traceId(),
                                nextAttempt
                        );

                        LOGGER.warn(
                                "Payment attempt failed. "
                                        + "Retrying with the same "
                                        + "idempotency key. "
                                        + "traceId={}, nextAttempt={}, reason={}",
                                paymentRequest.traceId(),
                                nextAttempt,
                                safeMessage(cause)
                        );

                        return attemptPayment(
                                paymentRequest,
                                nextAttempt
                        );
                    }

                    LOGGER.error(
                            "Payment failed after all attempts. "
                                    + "traceId={}, attempts={}, reason={}",
                            paymentRequest.traceId(),
                            attemptNumber,
                            safeMessage(cause)
                    );

                    return CompletableFuture
                            .<PaymentGatewayResponse>failedFuture(
                                    cause
                            );
                })
                .thenCompose(Function.identity());
    }

    private CompletableFuture<PaymentGatewayResponse>
    sendOnce(
            PaymentGatewayRequest paymentRequest
    ) {
        final String requestJson;

        try {
            requestJson =
                    objectMapper.writeValueAsString(
                            paymentRequest
                    );

        } catch (Exception exception) {
            return CompletableFuture.failedFuture(
                    new PaymentServiceException(
                            "Could not serialize payment request.",
                            exception
                    )
            );
        }

        HttpRequest httpRequest = HttpRequest
                .newBuilder(paymentEndpoint)
                .timeout(REQUEST_TIMEOUT)
                .header(
                        "Content-Type",
                        "application/json"
                )
                .header(
                        "Accept",
                        "application/json"
                )
                .POST(
                        HttpRequest.BodyPublishers
                                .ofString(requestJson)
                )
                .build();

        return httpClient.sendAsync(
                        httpRequest,
                        HttpResponse.BodyHandlers
                                .ofString()
                )
                .thenApply(this::handleResponse);
    }

    private PaymentGatewayResponse handleResponse(
            HttpResponse<String> response
    ) {
        int statusCode = response.statusCode();

        if (statusCode >= 200
                && statusCode < 300) {

            try {
                return objectMapper.readValue(
                        response.body(),
                        PaymentGatewayResponse.class
                );

            } catch (Exception exception) {
                throw new PaymentServiceException(
                        "Could not read payment-service response.",
                        exception
                );
            }
        }

        throw new PaymentServiceException(
                "Payment service returned HTTP "
                        + statusCode + ".",
                statusCode,
                response.body()
        );
    }

    private boolean isRetryable(
            Throwable cause
    ) {
        if (cause instanceof HttpTimeoutException) {
            return true;
        }

        if (cause instanceof IOException) {
            return true;
        }

        if (cause instanceof PaymentServiceException exception) {

            int statusCode =
                    exception.getStatusCode();

            return statusCode >= 500
                    && statusCode <= 599;
        }

        return false;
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

    private String removeTrailingSlash(
            String value
    ) {
        String result = value.trim();

        while (result.endsWith("/")) {
            result = result.substring(
                    0,
                    result.length() - 1
            );
        }

        return result;
    }
}