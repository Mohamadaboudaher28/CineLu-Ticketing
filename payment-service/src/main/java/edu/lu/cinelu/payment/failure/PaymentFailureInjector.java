package edu.lu.cinelu.payment.failure;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

@Service
public final class PaymentFailureInjector {

    private static final Logger LOGGER =
            LoggerFactory.getLogger(
                    PaymentFailureInjector.class
            );

    private final PaymentFailureMode failureMode;
    private final long delayMs;
    private final int randomErrorPercent;

    public PaymentFailureInjector(
            @Value("${cinelu.payment.failure.mode:NONE}")
            String configuredMode,

            @Value("${cinelu.payment.failure.delay-ms:0}")
            long delayMs,

            @Value("${cinelu.payment.failure.random-error-percent:50}")
            int randomErrorPercent
    ) {
        if (configuredMode == null
                || configuredMode.isBlank()) {

            throw new IllegalArgumentException(
                    "Payment failure mode must not be empty."
            );
        }

        try {
            this.failureMode =
                    PaymentFailureMode.valueOf(
                            configuredMode
                                    .trim()
                                    .toUpperCase(Locale.ROOT)
                    );

        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException(
                    "Unknown payment failure mode: "
                            + configuredMode,
                    exception
            );
        }

        if (delayMs < 0) {
            throw new IllegalArgumentException(
                    "Injected payment delay cannot be negative."
            );
        }

        if (randomErrorPercent < 0
                || randomErrorPercent > 100) {

            throw new IllegalArgumentException(
                    "Random error percentage must be between 0 and 100."
            );
        }

        this.delayMs = delayMs;
        this.randomErrorPercent =
                randomErrorPercent;
    }

    public void beforeProcessing() {
        switch (failureMode) {

            case NONE -> {
                // Normal payment processing.
            }

            case DELAY -> injectDelay();

            case ERROR -> injectError(
                    "Injected payment-service error."
            );

            case RANDOM_ERROR -> {
                int randomValue =
                        ThreadLocalRandom.current()
                                .nextInt(100);

                if (randomValue < randomErrorPercent) {
                    injectError(
                            "Random payment-service failure injected."
                    );
                }
            }
        }
    }

    private void injectDelay() {
        if (delayMs == 0) {
            return;
        }

        LOGGER.warn(
                "Injecting payment delay. delayMs={}",
                delayMs
        );

        try {
            TimeUnit.MILLISECONDS.sleep(delayMs);

        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();

            throw new InjectedPaymentFailureException(
                    "Injected payment delay was interrupted."
            );
        }
    }

    private void injectError(String message) {
        LOGGER.warn(message);

        throw new InjectedPaymentFailureException(
                message
        );
    }
}