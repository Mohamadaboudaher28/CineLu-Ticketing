# Architecture Decision Memo

## Decision

CineLU uses **one `ReentrantLock` per seat**, deterministic lock ordering, a bounded executor, and idempotent payment requests.

## Why This Design Was Selected

### Per-seat locking

A single global cinema lock would block every booking, even when customers select different seats.  
Per-seat locks allow unrelated reservations to run concurrently while protecting seats that are in conflict.

### Atomic multi-seat reservations

When several seats are selected, the system acquires all required locks before checking or changing any seat.  
The reservation therefore succeeds completely or fails without creating a partial booking.

### Deadlock prevention

Locks are acquired in sorted seat order, such as:

```text
A1 → A2 → A3
```

Every request follows the same order, preventing circular lock dependencies.

### Bounded executor

Reservation processing uses:

```text
10 worker threads
Queue capacity: 50
```

When the system is full, requests are rejected with `HTTP 429` instead of creating unlimited threads or consuming unlimited memory.

### Safe distributed payment

The booking service communicates with the payment service through HTTP.  
Retries use the same idempotency key, so one reservation cannot create duplicate transactions.

Payment outcomes are handled safely:

```text
APPROVED          → seats become SOLD
DECLINED          → seats return to AVAILABLE
TECHNICAL FAILURE → seats remain temporarily LOCKED
```

## Tradeoff

The system may reject or delay some requests during heavy load. This is acceptable because safe rejection is better than double booking, duplicate payment, or uncontrolled resource usage.

## Conclusion

This architecture provides concurrency, atomicity, overload protection, payment safety, and clear failure recovery with a simple design suitable for the CineLU project.
