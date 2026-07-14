package edu.lu.cinelu.booking.service;

import edu.lu.cinelu.booking.executor.BookingExecutor;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReentrantLock;
import java.util.stream.IntStream;

@Service
public final class SystemObservabilityService {

    /*
     * Both collections are bounded.
     * They cannot grow forever and exhaust memory.
     */
    private static final int MAX_LATENCY_SAMPLES = 10_000;
    private static final int MAX_EVENTS = 1_000;

    private final BookingExecutor bookingExecutor;

    private final Instant startedAt = Instant.now();

    private final AtomicLong bookingRequests =
            new AtomicLong();

    private final AtomicLong successfulBookings =
            new AtomicLong();

    private final AtomicLong failedBookings =
            new AtomicLong();

    private final AtomicLong rejectedBookings =
            new AtomicLong();

    private final AtomicLong checkoutRequests =
            new AtomicLong();

    private final AtomicLong confirmedCheckouts =
            new AtomicLong();

    private final AtomicLong declinedPayments =
            new AtomicLong();

    private final AtomicLong unavailablePayments =
            new AtomicLong();

    private final AtomicLong paymentRetries =
            new AtomicLong();

    private final AtomicLong paymentTimeouts =
            new AtomicLong();

    private final AtomicLong expiredSeatsReleased =
            new AtomicLong();

    private final AtomicLong eventSequence =
            new AtomicLong();

    /*
     * ArrayDeque is not thread-safe by itself,
     * so access is protected using explicit locks.
     */
    private final ArrayDeque<Long> latencySamplesNanoseconds =
            new ArrayDeque<>();

    private final ReentrantLock latencyLock =
            new ReentrantLock();

    private final ArrayDeque<SystemEvent> eventLog =
            new ArrayDeque<>();

    private final ReentrantLock eventLock =
            new ReentrantLock();

    public SystemObservabilityService(
            BookingExecutor bookingExecutor
    ) {
        this.bookingExecutor = bookingExecutor;

        recordEvent(
                "SYSTEM_STARTED",
                "booking-service",
                null,
                "Booking observability service started."
        );
    }

    public long startTimer() {
        return System.nanoTime();
    }

    public void recordBookingStarted(
            String seatId
    ) {
        bookingRequests.incrementAndGet();

        recordEvent(
                "BOOKING_RECEIVED",
                seatId,
                null,
                "A booking request was received."
        );
    }

    public void recordBookingSucceeded(
            long startNanoseconds,
            String seatId,
            String reservationId
    ) {
        successfulBookings.incrementAndGet();

        recordLatency(startNanoseconds);

        recordEvent(
                "SEAT_LOCKED",
                seatId,
                null,
                "Seat locked by reservation "
                        + reservationId + "."
        );
    }

    public void recordBookingFailed(
            long startNanoseconds,
            String seatId,
            String message
    ) {
        failedBookings.incrementAndGet();

        recordLatency(startNanoseconds);

        recordEvent(
                "BOOKING_FAILED",
                seatId,
                null,
                message
        );
    }

    public void recordBookingRejected(
            long startNanoseconds,
            String seatId
    ) {
        rejectedBookings.incrementAndGet();

        recordLatency(startNanoseconds);

        recordEvent(
                "BOOKING_REJECTED",
                seatId,
                null,
                "The bounded booking executor was full."
        );
    }

    public void recordCheckoutStarted(
            String reservationId,
            String traceId
    ) {
        checkoutRequests.incrementAndGet();

        recordEvent(
                "PAYMENT_STARTED",
                reservationId,
                traceId,
                "Checkout started."
        );
    }

    public void recordCheckoutConfirmed(
            long startNanoseconds,
            String reservationId,
            String traceId,
            String transactionId
    ) {
        confirmedCheckouts.incrementAndGet();

        recordLatency(startNanoseconds);

        recordEvent(
                "BOOKING_CONFIRMED",
                reservationId,
                traceId,
                "Payment approved. transactionId="
                        + transactionId
        );
    }

    public void recordPaymentDeclined(
            long startNanoseconds,
            String reservationId,
            String traceId
    ) {
        declinedPayments.incrementAndGet();

        recordLatency(startNanoseconds);

        recordEvent(
                "PAYMENT_DECLINED",
                reservationId,
                traceId,
                "Payment declined and seat released."
        );
    }

    public void recordPaymentUnavailable(
            long startNanoseconds,
            String reservationId,
            String traceId,
            String message
    ) {
        unavailablePayments.incrementAndGet();

        recordLatency(startNanoseconds);

        recordEvent(
                "PAYMENT_UNAVAILABLE",
                reservationId,
                traceId,
                message
        );
    }

    public void recordPaymentRetry(
            String reservationId,
            String traceId,
            int attempt
    ) {
        paymentRetries.incrementAndGet();

        recordEvent(
                "PAYMENT_RETRY",
                reservationId,
                traceId,
                "Retrying payment. attempt=" + attempt
        );
    }

    public void recordPaymentTimeout(
            String reservationId,
            String traceId
    ) {
        paymentTimeouts.incrementAndGet();

        recordEvent(
                "PAYMENT_TIMEOUT",
                reservationId,
                traceId,
                "Payment request exceeded its timeout."
        );
    }

    public void recordExpiredSeatsReleased(
            int releasedCount
    ) {
        if (releasedCount <= 0) {
            return;
        }

        expiredSeatsReleased.addAndGet(releasedCount);

        recordEvent(
                "EXPIRED_SEATS_RELEASED",
                "cinema-hall",
                null,
                "Released expired reservations. count="
                        + releasedCount
        );
    }

    public MetricsSnapshot getMetrics() {

        long uptimeMilliseconds = Math.max(
                1L,
                Duration.between(
                        startedAt,
                        Instant.now()
                ).toMillis()
        );

        double uptimeSeconds =
                uptimeMilliseconds / 1_000.0;

        long completedBookingWork =
                successfulBookings.get()
                        + failedBookings.get()
                        + rejectedBookings.get();

        double throughput =
                completedBookingWork / uptimeSeconds;

        PercentileSnapshot percentiles =
                calculatePercentiles();

        return new MetricsSnapshot(
                Instant.now(),
                uptimeSeconds,

                bookingRequests.get(),
                successfulBookings.get(),
                failedBookings.get(),
                rejectedBookings.get(),

                checkoutRequests.get(),
                confirmedCheckouts.get(),
                declinedPayments.get(),
                unavailablePayments.get(),

                paymentRetries.get(),
                paymentTimeouts.get(),
                expiredSeatsReleased.get(),

                throughput,

                percentiles.p50Milliseconds(),
                percentiles.p95Milliseconds(),
                percentiles.p99Milliseconds(),
                percentiles.sampleCount(),

                bookingExecutor.getWorkerCount(),
                bookingExecutor.getActiveWorkerCount(),
                bookingExecutor.getQueueDepth(),
                bookingExecutor.getQueueCapacity(),
                bookingExecutor.getCompletedTaskCount()
        );
    }

    public List<SystemEvent> getEvents(
            int requestedLimit
    ) {
        int limit = Math.max(
                1,
                Math.min(requestedLimit, 500)
        );

        eventLock.lock();

        try {
            List<SystemEvent> result =
                    new ArrayList<>(limit);

            Iterator<SystemEvent> iterator =
                    eventLog.descendingIterator();

            while (iterator.hasNext()
                    && result.size() < limit) {

                result.add(iterator.next());
            }

            return List.copyOf(result);

        } finally {
            eventLock.unlock();
        }
    }

    public BenchmarkResult runBenchmark(
            int workItems
    ) {
        if (workItems < 1
                || workItems > 2_000_000) {

            throw new IllegalArgumentException(
                    "workItems must be between 1 and 2000000."
            );
        }

        long sequentialStart =
                System.nanoTime();

        long sequentialChecksum =
                IntStream.range(0, workItems)
                        .mapToLong(
                                SystemObservabilityService
                                        ::cpuWork
                        )
                        .sum();

        long sequentialNanoseconds =
                System.nanoTime() - sequentialStart;

        long parallelStart =
                System.nanoTime();

        long parallelChecksum =
                IntStream.range(0, workItems)
                        .parallel()
                        .mapToLong(
                                SystemObservabilityService
                                        ::cpuWork
                        )
                        .sum();

        long parallelNanoseconds =
                System.nanoTime() - parallelStart;

        double sequentialMilliseconds =
                sequentialNanoseconds / 1_000_000.0;

        double parallelMilliseconds =
                parallelNanoseconds / 1_000_000.0;

        double speedup =
                parallelMilliseconds == 0.0
                        ? 0.0
                        : sequentialMilliseconds
                          / parallelMilliseconds;

        boolean sameChecksum =
                sequentialChecksum == parallelChecksum;

        recordEvent(
                "CPU_BENCHMARK_COMPLETED",
                "benchmark",
                null,
                "workItems=" + workItems
                        + ", sameChecksum="
                        + sameChecksum
        );

        return new BenchmarkResult(
                workItems,
                Runtime.getRuntime()
                        .availableProcessors(),
                sequentialMilliseconds,
                parallelMilliseconds,
                speedup,
                sequentialChecksum,
                parallelChecksum,
                sameChecksum
        );
    }

    public void recordEvent(
            String eventType,
            String entityId,
            String traceId,
            String message
    ) {
        SystemEvent event =
                new SystemEvent(
                        eventSequence.incrementAndGet(),
                        Instant.now(),
                        eventType,
                        entityId,
                        traceId,
                        message,
                        Thread.currentThread().getName()
                );

        eventLock.lock();

        try {
            eventLog.addLast(event);

            while (eventLog.size() > MAX_EVENTS) {
                eventLog.removeFirst();
            }

        } finally {
            eventLock.unlock();
        }
    }

    private void recordLatency(
            long startNanoseconds
    ) {
        long elapsedNanoseconds =
                Math.max(
                        0L,
                        System.nanoTime()
                                - startNanoseconds
                );

        latencyLock.lock();

        try {
            latencySamplesNanoseconds.addLast(
                    elapsedNanoseconds
            );

            while (latencySamplesNanoseconds.size()
                    > MAX_LATENCY_SAMPLES) {

                latencySamplesNanoseconds
                        .removeFirst();
            }

        } finally {
            latencyLock.unlock();
        }
    }

    private PercentileSnapshot calculatePercentiles() {

        long[] samples;

        latencyLock.lock();

        try {
            samples = latencySamplesNanoseconds
                    .stream()
                    .mapToLong(Long::longValue)
                    .toArray();

        } finally {
            latencyLock.unlock();
        }

        if (samples.length == 0) {
            return new PercentileSnapshot(
                    0.0,
                    0.0,
                    0.0,
                    0
            );
        }

        Arrays.sort(samples);

        return new PercentileSnapshot(
                percentileMilliseconds(samples, 50),
                percentileMilliseconds(samples, 95),
                percentileMilliseconds(samples, 99),
                samples.length
        );
    }

    private double percentileMilliseconds(
            long[] sortedSamples,
            int percentile
    ) {
        int index = (int) Math.ceil(
                percentile / 100.0
                        * sortedSamples.length
        ) - 1;

        index = Math.max(
                0,
                Math.min(
                        index,
                        sortedSamples.length - 1
                )
        );

        return sortedSamples[index]
                / 1_000_000.0;
    }

    /*
     * Deterministic CPU-bound work used only
     * by the benchmark endpoint.
     */
    private static long cpuWork(int value) {

        long result = value + 1L;

        for (int iteration = 0;
             iteration < 200;
             iteration++) {

            result =
                    result * 1_664_525L
                            + 1_013_904_223L;

            result ^= result >>> 13;
        }

        return result;
    }

    public record MetricsSnapshot(
            Instant generatedAt,
            double uptimeSeconds,

            long bookingRequests,
            long successfulBookings,
            long failedBookings,
            long rejectedBookings,

            long checkoutRequests,
            long confirmedCheckouts,
            long declinedPayments,
            long unavailablePayments,

            long paymentRetries,
            long paymentTimeouts,
            long expiredSeatsReleased,

            double throughputPerSecond,

            double p50LatencyMilliseconds,
            double p95LatencyMilliseconds,
            double p99LatencyMilliseconds,
            int latencySampleCount,

            int workerCount,
            int activeWorkers,
            int queueDepth,
            int queueCapacity,
            long executorCompletedTasks
    ) {
    }

    public record SystemEvent(
            long sequence,
            Instant timestamp,
            String eventType,
            String entityId,
            String traceId,
            String message,
            String threadName
    ) {
    }

    public record BenchmarkResult(
            int workItems,
            int availableProcessors,
            double sequentialMilliseconds,
            double parallelMilliseconds,
            double speedup,
            long sequentialChecksum,
            long parallelChecksum,
            boolean sameChecksum
    ) {
    }

    private record PercentileSnapshot(
            double p50Milliseconds,
            double p95Milliseconds,
            double p99Milliseconds,
            int sampleCount
    ) {
    }
}