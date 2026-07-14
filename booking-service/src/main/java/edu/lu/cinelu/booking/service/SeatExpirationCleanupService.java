package edu.lu.cinelu.booking.service;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;

@Service
public final class SeatExpirationCleanupService {

    private static final Logger LOGGER =
            LoggerFactory.getLogger(
                    SeatExpirationCleanupService.class
            );

    private final CinemaHall cinemaHall;
    private final SystemObservabilityService observability;
    private final long cleanupIntervalMs;

    private final ScheduledExecutorService scheduler =
            Executors.newSingleThreadScheduledExecutor(
                    new CleanupThreadFactory()
            );

    public SeatExpirationCleanupService(
            CinemaHall cinemaHall,
            SystemObservabilityService observability,
            @Value(
                    "${cinelu.booking.cleanup-interval-ms:10000}"
            )
            long cleanupIntervalMs
    ) {
        if (cleanupIntervalMs <= 0) {
            throw new IllegalArgumentException(
                    "Cleanup interval must be positive."
            );
        }

        this.cinemaHall = cinemaHall;
        this.observability = observability;
        this.cleanupIntervalMs = cleanupIntervalMs;
    }

    @PostConstruct
    public void startCleanupTask() {

        scheduler.scheduleWithFixedDelay(
                this::cleanupSafely,
                cleanupIntervalMs,
                cleanupIntervalMs,
                TimeUnit.MILLISECONDS
        );

        LOGGER.info(
                "Seat expiration cleanup started. intervalMs={}",
                cleanupIntervalMs
        );

        observability.recordEvent(
                "CLEANUP_STARTED",
                "seat-expiration-cleaner",
                null,
                "Cleanup interval is "
                        + cleanupIntervalMs
                        + " milliseconds."
        );
    }

    private void cleanupSafely() {
        try {
            int releasedSeats =
                    cinemaHall.releaseExpiredSeats(
                            Instant.now()
                    );

            if (releasedSeats > 0) {
                LOGGER.info(
                        "Expired seat reservations released. count={}",
                        releasedSeats
                );

                observability
                        .recordExpiredSeatsReleased(
                                releasedSeats
                        );
            }

        } catch (Exception exception) {

            LOGGER.error(
                    "Seat expiration cleanup failed.",
                    exception
            );

            observability.recordEvent(
                    "CLEANUP_FAILED",
                    "seat-expiration-cleaner",
                    null,
                    exception.getMessage()
            );
        }
    }

    @PreDestroy
    public void shutdown() {

        LOGGER.info(
                "Stopping seat expiration cleanup."
        );

        observability.recordEvent(
                "CLEANUP_STOPPING",
                "seat-expiration-cleaner",
                null,
                "Seat cleanup scheduler is stopping."
        );

        scheduler.shutdown();

        try {
            if (!scheduler.awaitTermination(
                    5,
                    TimeUnit.SECONDS
            )) {
                scheduler.shutdownNow();
            }

        } catch (InterruptedException exception) {
            scheduler.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    private static final class CleanupThreadFactory
            implements ThreadFactory {

        @Override
        public Thread newThread(Runnable task) {

            Thread thread = new Thread(
                    task,
                    "seat-expiration-cleaner"
            );

            thread.setDaemon(false);

            return thread;
        }
    }
}