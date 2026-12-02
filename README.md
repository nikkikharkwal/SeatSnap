# SeatSnap

**Live seat reservations for events.** Pick a seat, hold it for five minutes, and confirm your booking. The built-in concurrency lab lets you see what happens when 50 people go for the same seat.

A Java 21 reservation service for a 32-seat auditorium. SeatSnap explores one question: when multiple visitors try to hold the same seat, which request wins, and what happens to the others?

## Live demo

[Try SeatSnap](https://seatsnap.onrender.com/). Click **Run contention test** to see what happens when 50 concurrent requests try to hold the same seat.

| Hold attempts | Successful holds | Conflicts | Holds stored in PostgreSQL |
|---:|---:|---:|---:|
| 50 | 1 | 49 | 1 |

This result was observed on the deployed app. The test uses an isolated seat, so visitors can repeat it without affecting the public seating plan.
## Run on a Mac

Install and start Docker Desktop. Open Terminal, enter the extracted project directory containing `compose.yaml`, and run:

```sh
docker compose up --build
```

Open **http://localhost:8080**. The first build downloads Java dependencies and container images. Stop with Ctrl+C and run `docker compose down`. The database lives in a named volume and survives restarts.

## Two-minute demo

1. Open the seat map in two separate browser windows (use a private window for the second visitor).
2. Select A1 in both windows. Hold it in the first. The second sees it held on its next refresh. If both submit together, only one request succeeds.
3. Confirm the seat. The service returns a booking reference. Repeating confirmation with the same hold token returns the original reference, including after the original deadline.
4. Choose **Run contention test**. The Java service releases 50 virtual-thread tasks together against an isolated seat. They use the same transactional hold method as the booking API. The response reports successful attempts, conflicts and a database count before removing the test seat.

The lab measures concurrent service calls through the connection pool. Each visitor window stores its own hold tokens in session storage. A token is the credential for confirming that seat; the public seat map never returns tokens or booking references.

## Reservation rules

| State | What happens next |
| --- | --- |
| Available | A successful hold issues a random token with a five-minute expiry. |
| Held before expiry | Only the token holder can confirm. Competing holds receive HTTP 409. |
| Held at or after expiry | The seat is immediately eligible for a new hold. The previous token can no longer create a booking. |
| Booked | The seat stays booked. Resubmitting the winning token returns the same booking reference. |

## Why the last seat cannot be booked twice

PostgreSQL holds a row lock through each reservation transaction. After obtaining the lock, the service evaluates the current state using the database clock. A waiting confirmation must therefore pass the expiry check after it acquires the lock. The successful confirmation stores the booking reference in the seat row; retries preserve it. Separate seats have separate locks.

Expiry is evaluated on reads and writes, so availability does not depend on a cleanup job. The browser countdown is informational. The database decides whether the hold is still valid.

## API

| Method | Path | Result |
| --- | --- | --- |
| GET | /api/seats | Public availability snapshot |
| POST | /api/seats/{id}/hold | Seat ID, hold token and expiry |
| POST | /api/seats/{id}/confirm | Seat ID and booking reference. Requires the X-Hold-Token header. |
| POST | /api/lab | Counts for 50 competing hold attempts on a temporary seat |

## Integration tests

With Java 21 JDK, Maven and Docker running:

```sh
mvn verify
```

JUnit and Testcontainers create a temporary PostgreSQL database. Tests cover 50-way contention, rejection of another visitor’s token, confirmation retries after expiry, and replacement of an expired hold. A GitHub Actions workflow runs the suite on pushes and pull requests.

## Project scope

The repository contains the Spring Boot API, PostgreSQL schema, browser interface, Docker Compose configuration and tests. It runs locally with one event and no payment or account system. Hosting the full application requires a Java or container host and PostgreSQL. GitHub Pages alone can only serve static files.

**Author:** Nikhilesh Singh
