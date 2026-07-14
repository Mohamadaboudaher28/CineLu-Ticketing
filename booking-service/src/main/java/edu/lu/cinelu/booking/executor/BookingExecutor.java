package edu.lu.cinelu.booking.executor;

import jakarta.annotation.PreDestroy;

import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

public final class BookingExecutor {

    private static final int WORKER_COUNT = 10;
    private static final int QUEUE_CAPACITY = 50;

    private final ThreadPoolExecutor executor;

    public BookingExecutor() {
        this.executor = new ThreadPoolExecutor(
                WORKER_COUNT,
                WORKER_COUNT,
                0L,
                TimeUnit.MILLISECONDS,
                new LinkedBlockingQueue<>(QUEUE_CAPACITY),
                new BookingThreadFactory(),
                new ThreadPoolExecutor.AbortPolicy()
        );
    }

    public <T> CompletableFuture<T> submit(
            Supplier<T> task
    ) {
        Objects.requireNonNull(
                task,
                "Task must not be null."
        );

        CompletableFuture<T> future =
                new CompletableFuture<>();

        try {
            executor.execute(() -> {
                try {
                    T result = task.get();
                    future.complete(result);
                } catch (Throwable exception) {
                    future.completeExceptionally(exception);
                }
            });
        } catch (RejectedExecutionException exception) {
            future.completeExceptionally(exception);
        }

        return future;
    }

    public int getActiveWorkerCount() {
        return executor.getActiveCount();
    }

    public int getQueueDepth() {
        return executor.getQueue().size();
    }

    public int getQueueCapacity() {
        return QUEUE_CAPACITY;
    }

    public int getWorkerCount() {
        return WORKER_COUNT;
    }

    public long getCompletedTaskCount() {
        return executor.getCompletedTaskCount();
    }

    public boolean isShutdown() {
        return executor.isShutdown();
    }

    @PreDestroy
    public void shutdown() {
        executor.shutdown();

        try {
            boolean terminated = executor.awaitTermination(
                    Duration.ofSeconds(20).toMillis(),
                    TimeUnit.MILLISECONDS
            );

            if (!terminated) {
                executor.shutdownNow();
            }
        } catch (InterruptedException exception) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    private static final class BookingThreadFactory
            implements ThreadFactory {

        private final AtomicInteger threadNumber =
                new AtomicInteger(1);

        @Override
        public Thread newThread(Runnable task) {
            Thread thread = new Thread(
                    task,
                    "booking-worker-"
                            + threadNumber.getAndIncrement()
            );

            thread.setDaemon(false);

            return thread;
        }
    }
}