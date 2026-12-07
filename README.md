# Funds Transfer Service

**Project Status**: 🚧 In Development | Deployed to cloud

## 📖 Overview

A Java Spring Boot REST API for managing user accounts, deposits,
and funds transfers, with a focus on transactional correctness,
concurrency safety, retry safety, and secure resource access.

The application is containerized, automatically tested through GitHub Actions, and deployed to the cloud.
It handles simulated funds and is not a production banking system.

## 🛠️ Tech Stack

| Category          | Technologies                                      |
| ----------------- | ------------------------------------------------- |
| Backend           | Java 17, Spring Boot, Spring Security             |
| Database          | PostgreSQL 16, Spring Data JPA, Hibernate, Flyway |
| Testing           | JUnit 5, Mockito, Testcontainers, MockMvc         |
| DevOps            | Docker, Docker Compose, GitHub Actions            |
| Cloud hosting     | Render, Neon                                      |
| Development tools | Maven, Git, Postman                               |

## ✅ Implemented features

| Area                  | Current implementation                                                                                       |
| --------------------- | ------------------------------------------------------------------------------------------------------------ |
| User management       | User registration and database-backed user identities                                                        |
| Authentication        | Stateless JWT authentication with BCrypt password hashing                                                    |
| Authorization         | Account ownership enforcement, participant-scoped transfer history, and role-based access control foundation |
| Accounts              | Create accounts, retrieve owned accounts, and deposit funds                                                  |
| Transfers             | Authorized fund transfers and participant-scoped transfer history                                            |
| Transaction safety    | Atomic balance updates, transfer recording, and idempotency reservation completion                           |
| Concurrency           | Pessimistic row-level locking to prevent lost updates                                                        |
| Transfer idempotency  | User-scoped atomic key reservation, identical-request replay, and conflicting-payload rejection              |
| Idempotency lifecycle | SHA-256 request fingerprinting, 24-hour key retention, and scheduled cleanup                                 |
| Validation and errors | Request validation and structured business error responses                                                   |
| Health check          | Public `/healthz` endpoint for basic application availability                                                |

## 🧠 Key Engineering Decisions

**1. Transaction boundaries**. Debit, credit, transfer history, and idempotency reservation completion
share a transaction. A failed operation rolls back the whole unit of work.

**2. Pessimistic locking for balances**. Transfers acquire affected account locks in ascending ID order
to reduce deadlock risk; deposits lock the account being modified. This addresses lost updates under
concurrent operations.

**3. Atomic idempotency-key reservation**. A check-then-insert sequence is vulnerable to a race.
PostgreSQL's composite unique
constraint on `(user_id, idempotency_key)` and
`ON CONFLICT DO NOTHING` coordinate competing inserts across
application instances while isolating each user's idempotency keys.

**4. Replay versus duplication**. An identical retry returns the stored transfer ID. A mismatched payload
produces a conflict. If the initial transaction fails, its reservation rolls back and the key can be reserved again.

**5. Resource-level authorization**. Account ownership is enforced
through database queries using the authenticated user's identity.
Transfers require ownership of the source account, while transfer
history is accessible only to participants.

**6. Stateless JWT authentication**. User credentials are verified
against BCrypt password hashes stored in PostgreSQL. Signed JWTs
establish authenticated identities without server-side sessions.
Role authorities provide the foundation for role-based access control.

## 🧪 Testing

Automated coverage includes service unit tests, PostgreSQL integration tests, concurrency integration tests,
and HTTP security tests.

Concurrency tests verify lost-update prevention for deposits and transfers, identical-request replay, and same-key conflicts
using real PostgreSQL through Testcontainers.
GitHub Actions builds and tests the application on pushes to `main` and pull requests targeting `main`.

Authorization regression tests verify account ownership,
unauthorized deposit and transfer rejection, participant-scoped
transfer history, and user-scoped idempotency using real PostgreSQL.

## ☁️ Cloud Deployment

The application is deployed on Render with a managed PostgreSQL database hosted on Neon.

**Live API:** [Health Check](https://fintech-ledger-8ges.onrender.com/healthz)

Financial endpoints require JWT Bearer authentication.
User registration, login, and the health-check endpoint are public.

Database migrations are managed through Flyway. Production
configuration and signing secrets are supplied through environment
variables.

The free hosting instance may require a cold start after periods of inactivity.

## 🗺️ Roadmap

### Near-term priorities

- React + TypeScript frontend integration
- Account model enhancement
- Deposit history and idempotent deposits
- Pagination, filtering, and sorting
- API rate limiting

### Longer-term improvements

- Durable business-operation identifiers and retry policies
- Double-entry accounting and reconciliation
- Refresh token lifecycle management
- Audit logging and administrative operations
- Event-driven architecture
- Observability and application monitoring
- Automated deployment pipeline

## 📚 Documentation

- [System Architecture](docs/ARCHITECTURE.md)
- [API Reference](docs/API.md)
