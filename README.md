

# 🎬 CineLU Tickets

### Concurrent & Distributed Cinema Booking System

**Lebanese University — Faculty of Engineering III**  
**Concurrent Programming Final Project · 2025–2026**


---

## Overview

**CineLU Tickets** is a professional cinema booking application where customers choose a movie, select one or more seats, complete a simulated payment, and receive a ticket confirmation.

The system is designed to stay correct when many users access it at the same time.

---

## Chosen Topic

### Topic C — Distributed Order / Transaction Processing

Cinema booking is a transaction problem because several customers may request the same seat or repeat the same payment request at the same time.

---

## Technologies

| Backend | Concurrency | Interface |
|---|---|---|
| Java 21 | ReentrantLock | HTML |
| Spring Boot | ConcurrentHashMap | CSS |
| Gradle | Bounded Executor | JavaScript |
| HTTP / JSON | CompletableFuture | Responsive UI |

---

## What the Project Does

- Reserves one or multiple seats atomically.
- Prevents double booking and partial reservations.
- Processes payment through a separate service.
- Prevents duplicate payments using idempotency.
- Handles declined payments, technical failures, retry, and cleanup.
- Demonstrates 100 concurrent customers with one winner and zero double bookings.

---

## System Architecture


![CineLU System Architecture](docs/diagrams/system-architecture.png)


---

## Concurrency Proof


![CineLU Concurrency Proof](docs/diagrams/concurrency-proof.png)


---

## How to Use

1. Start the payment service.
2. Start the booking service.
3. Open the customer interface.
4. Choose a movie and seats.
5. Enter the payment information and confirm the booking.
6. Open the concurrency page to run the 100-customer race.

---

## Main Result

> **Exactly one customer can reserve a contested seat, while all other requests fail safely.**

---

## Team

- **Mohamad Abou Daher**
- **Bassima Karaki**
