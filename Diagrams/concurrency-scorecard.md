# Concurrency Scorecard

## CineLU Tickets

| Requirement | Solution Used | Project Evidence |
|---|---|---|
| **Thread safety** | One `ReentrantLock` for each seat | Only one request can change the same seat at a time |
| **No double booking** | Seat availability is checked and updated while holding the lock | 100-customer test produces **1 winner and 0 double bookings** |
| **Atomic multi-seat booking** | All selected seat locks are acquired before any seat is updated | The customer receives all selected seats or none |
| **Deadlock prevention** | Seat locks are always acquired in sorted order | Concurrent group bookings cannot create circular waiting |
| **Bounded execution** | 10 worker threads and queue capacity 50 | Excess load is rejected safely with **HTTP 429** |
| **Payment idempotency** | One stable idempotency key per reservation | Retried payment requests return the original transaction |
| **Failure handling** | Timeout, one retry, safe fallback, and expiration cleanup | Technical failures keep seats temporarily `LOCKED` |
| **Observability** | Metrics, event log, latency percentiles, and queue depth | Runtime behavior can be inspected during testing |

## Final Result

CineLU remains correct under concurrent access, prevents duplicate reservations and payments, and fails safely during overload or payment-service errors.
