package edu.lu.cinelu.booking.service;

import edu.lu.cinelu.booking.domain.SeatState;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CinemaHallConcurrencyTest {

    @Test
    void oneHundredUsersCompeteForOneSeat()
            throws InterruptedException {

        CinemaHall hall = new CinemaHall(
                List.of("A1"),
                Duration.ofMinutes(5)
        );

        int users = 100;

        ExecutorService executor =
                Executors.newFixedThreadPool(users);

        /*
         * Confirms that all 100 users reached
         * the starting point.
         */
        CountDownLatch readySignal =
                new CountDownLatch(users);

        /*
         * All users wait until the test sends
         * the start signal.
         */
        CountDownLatch startSignal =
                new CountDownLatch(1);

        /*
         * Allows the test to wait until all
         * reservation attempts finish.
         */
        CountDownLatch finishedSignal =
                new CountDownLatch(users);

        AtomicInteger successfulReservations =
                new AtomicInteger();

        for (int i = 0; i < users; i++) {
            int userNumber = i;

            executor.submit(() -> {
                try {
                    readySignal.countDown();
                    startSignal.await();

                    boolean reserved = hall.reserveSeat(
                            "A1",
                            "reservation-" + userNumber
                    );

                    if (reserved) {
                        successfulReservations.incrementAndGet();
                    }

                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                } finally {
                    finishedSignal.countDown();
                }
            });
        }

        /*
         * Wait until all users are ready before
         * starting the race.
         */
        assertTrue(
                readySignal.await(10, TimeUnit.SECONDS),
                "Not all users became ready."
        );

        long startTime = System.nanoTime();

        // Start all 100 users together.
        startSignal.countDown();

        assertTrue(
                finishedSignal.await(10, TimeUnit.SECONDS),
                "Not all users finished."
        );

        long elapsedNanoseconds =
                System.nanoTime() - startTime;

        executor.shutdown();

        assertTrue(
                executor.awaitTermination(
                        5,
                        TimeUnit.SECONDS
                ),
                "Executor did not terminate."
        );

        int successful =
                successfulReservations.get();

        int rejected =
                users - successful;

        int doubleBookings =
                Math.max(0, successful - 1);

        double elapsedMilliseconds =
                elapsedNanoseconds / 1_000_000.0;

        System.out.println();
        System.out.println(
                "========== SAME-SEAT STRESS TEST =========="
        );
        System.out.println(
                "Simulated users: " + users
        );
        System.out.println(
                "Requested seat: A1"
        );
        System.out.println(
                "Successful reservations: " + successful
        );
        System.out.println(
                "Rejected reservations: " + rejected
        );
        System.out.println(
                "Double bookings: " + doubleBookings
        );
        System.out.printf(
                "Execution time: %.3f ms%n",
                elapsedMilliseconds
        );
        System.out.println(
                "Final seat state: "
                        + hall.getSeatState("A1")
        );
        System.out.println(
                "Winning reservation: "
                        + hall.getReservationId("A1")
        );
        System.out.println(
                "==========================================="
        );

        assertEquals(
                1,
                successful,
                "Exactly one user must reserve A1."
        );

        assertEquals(
                99,
                rejected,
                "The other 99 users must be rejected."
        );

        assertEquals(
                0,
                doubleBookings,
                "A1 must never be double-booked."
        );

        assertEquals(
                SeatState.LOCKED,
                hall.getSeatState("A1")
        );
    }

    @Test
    void oneHundredUsersCompeteForFifteenSeats()
            throws InterruptedException {

        List<String> seatIds = List.of(
                "A1", "A2", "A3", "A4", "A5",
                "B1", "B2", "B3", "B4", "B5",
                "C1", "C2", "C3", "C4", "C5"
        );

        CinemaHall hall = new CinemaHall(
                seatIds,
                Duration.ofMinutes(5)
        );

        int users = 100;

        ExecutorService executor =
                Executors.newFixedThreadPool(users);

        CountDownLatch readySignal =
                new CountDownLatch(users);

        CountDownLatch startSignal =
                new CountDownLatch(1);

        CountDownLatch finishedSignal =
                new CountDownLatch(users);

        AtomicInteger successfulReservations =
                new AtomicInteger();

        /*
         * Stores the number of successful reservations
         * for every individual seat.
         */
        Map<String, AtomicInteger> successesPerSeat =
                new ConcurrentHashMap<>();

        for (String seatId : seatIds) {
            successesPerSeat.put(
                    seatId,
                    new AtomicInteger()
            );
        }

        for (int i = 0; i < users; i++) {
            int userNumber = i;

            executor.submit(() -> {
                try {
                    readySignal.countDown();
                    startSignal.await();

                    /*
                     * Distribute users over the 15 seats.
                     *
                     * User 0  -> A1
                     * User 1  -> A2
                     * ...
                     * User 14 -> C5
                     * User 15 -> A1 again
                     */
                    String seatId = seatIds.get(
                            userNumber % seatIds.size()
                    );

                    boolean reserved = hall.reserveSeat(
                            seatId,
                            "reservation-" + userNumber
                    );

                    if (reserved) {
                        successfulReservations.incrementAndGet();

                        successesPerSeat
                                .get(seatId)
                                .incrementAndGet();
                    }

                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                } finally {
                    finishedSignal.countDown();
                }
            });
        }

        assertTrue(
                readySignal.await(10, TimeUnit.SECONDS),
                "Not all users became ready."
        );

        long startTime = System.nanoTime();

        startSignal.countDown();

        assertTrue(
                finishedSignal.await(10, TimeUnit.SECONDS),
                "Not all users finished."
        );

        long elapsedNanoseconds =
                System.nanoTime() - startTime;

        executor.shutdown();

        assertTrue(
                executor.awaitTermination(
                        5,
                        TimeUnit.SECONDS
                ),
                "Executor did not terminate."
        );

        int successful =
                successfulReservations.get();

        int rejected =
                users - successful;

        int doubleBookings = successesPerSeat
                .values()
                .stream()
                .mapToInt(counter ->
                        Math.max(0, counter.get() - 1)
                )
                .sum();

        double elapsedMilliseconds =
                elapsedNanoseconds / 1_000_000.0;

        System.out.println();
        System.out.println(
                "========== FIFTEEN-SEAT STRESS TEST =========="
        );
        System.out.println(
                "Simulated users: " + users
        );
        System.out.println(
                "Available seats: " + seatIds.size()
        );
        System.out.println(
                "Successful reservations: " + successful
        );
        System.out.println(
                "Rejected reservations: " + rejected
        );
        System.out.println(
                "Double bookings: " + doubleBookings
        );
        System.out.printf(
                "Execution time: %.3f ms%n",
                elapsedMilliseconds
        );

        System.out.println();
        System.out.println(
                "Successful reservation count per seat:"
        );

        for (String seatId : seatIds) {
            System.out.println(
                    seatId + " -> "
                            + successesPerSeat
                            .get(seatId)
                            .get()
            );
        }

        System.out.println(
                "=============================================="
        );

        assertEquals(
                15,
                successful,
                "Exactly one user should reserve each seat."
        );

        assertEquals(
                85,
                rejected,
                "The remaining 85 users should be rejected."
        );

        assertEquals(
                0,
                doubleBookings,
                "No seat should be reserved more than once."
        );

        /*
         * Verify every individual seat.
         */
        for (String seatId : seatIds) {
            assertEquals(
                    1,
                    successesPerSeat.get(seatId).get(),
                    seatId
                            + " must have exactly one successful reservation."
            );

            assertEquals(
                    SeatState.LOCKED,
                    hall.getSeatState(seatId),
                    seatId + " should be LOCKED."
            );
        }
    }
}