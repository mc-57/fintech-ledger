# 🏗️ System Architecture

## Overview

Funds Transfer Service is a single Spring Boot REST application backed by PostgreSQL. It follows a feature-based package structure (`account`, `transfer`, and `user`), with shared security, exception handling and health-check components.

```mermaid
flowchart TD
    Client[HTTP Client] --> Security[Spring Security - JWT]
    Security --> Controllers[REST Controllers]
    Controllers --> Services[Business Services]
    Services --> CurrentUser[CurrentUserService]
    CurrentUser --> Context[SecurityContextHolder]
    CurrentUser --> Repositories
    Services --> Repositories[Spring Data JPA Repositories]
    Repositories --> DB[(PostgreSQL)]
```

`TransferService` coordinates transfers and delegates account operations to `AccountService`. Keeping both features within one application and database allows transfers to execute within a single transaction.

## Database Design

| Table | Responsibility |
| --- | --- |
| `users` | Registered user identities, password hashes, and roles |
| `accounts` | Account owner names, balances, and user ownership |
| `transfers` | Sender, recipient, amount and transfer history |
| `transfer_idempotency` | User-scoped request keys, fingerprints, expiration, and completed transfer references |

Monetary values use Java `BigDecimal` and PostgreSQL `NUMERIC(19,2)` to avoid binary floating-point rounding errors. Database constraints enforce nonnegative balances and valid transfers. Flyway manages versioned schema migrations.


```mermaid
erDiagram
    users ||--o{ accounts : owns
    users ||--o{ transfer_idempotency : reserves
    accounts ||--o{ transfers : sends
    accounts ||--o{ transfers : receives
    transfers o|--o{ transfer_idempotency : referenced_by
```

### Ownership and integrity constraints

- Every account must reference an existing user through a
  non-nullable foreign key.
- Every idempotency reservation belongs to a registered user.
- A composite unique constraint on `(user_id, idempotency_key)`
  ensures idempotency keys are unique within each user's scope.
- Transfer records reference valid source and destination accounts.

## Key Engineering Decisions

### Transaction boundaries

A transfer verifies source account ownership, reserves a
user-scoped idempotency key, locks the affected accounts,
validates available funds, updates balances, persists the
transfer, and completes the reservation within one database
transaction.

If the transaction rolls back, the balance changes, transfer
record, and idempotency reservation are reverted together.

Deposits also execute within a transaction and acquire a
pessimistic write lock on an account owned by the authenticated
user before modifying its balance.

### Concurrency control

Account updates use PostgreSQL pessimistic write locks to prevent lost updates. Transfers acquire locks in ascending account-ID order to reduce deadlock risk, regardless of transfer direction.

Database-level locking coordinates requests across application instances sharing the same database. The trade-off is that competing operations must wait for locks to be released. Consistent lock ordering reduces, but does not eliminate, deadlock risk.

### Transfer idempotency

The application uses a composite unique constraint on
`(user_id, idempotency_key)` and `INSERT ... ON CONFLICT DO NOTHING`
to reserve idempotency keys atomically within each user's scope.

This avoids check-then-insert race conditions and prevents
idempotency key collisions between different users.

Request identity is determined by a SHA-256 fingerprint of the sender ID, recipient ID and normalized amount.

The following behaviors apply within the authenticated user's
idempotency scope.

| Key state | Behavior |
| --- | --- |
| New key | Reserve and execute the transfer |
| Unexpired key, identical payload | Return the original transfer without modifying balances |
| Unexpired key, different payload | Reject with `409 Conflict` |
| Expired key still stored | Reject with `409 Conflict` until cleanup |

Keys expire after 24 hours and are removed by a scheduled cleanup job. Transfer history is retained. After cleanup, a late retry may create a new transfer; the current design does not guarantee permanent duplicate prevention.

## Security

### Authentication

The API uses stateless JWT authentication. Registered users
are persisted in PostgreSQL, with passwords hashed using BCrypt.

During login, credentials are verified through Spring Security's
AuthenticationManager. Successful authentication produces a
signed JWT access token with a 15-minute expiration period.

Subsequent requests include the access token in the Authorization
header. Spring Security verifies the token and establishes the
authenticated identity in the SecurityContext.

The application does not maintain server-side authentication
sessions.

User registration, login, and `/healthz` are publicly accessible.
Financial endpoints require authentication.

```mermaid
sequenceDiagram
    participant C as Client
    participant S as Spring Security
    participant A as AuthService
    participant D as PostgreSQL
    participant B as Business API

    C->>A: Login credentials
    A->>S: Authenticate credentials
    S->>D: Retrieve user
    D-->>S: User details and password hash
    S-->>A: Authenticated identity
    A-->>C: Signed JWT access token

    C->>S: Request with Bearer token
    S->>S: Validate JWT
    alt Valid token
        S->>S: Establish SecurityContext
        S->>B: Forward authenticated request
        B->>B: Enforce resource authorization
        B-->>C: HTTP response
    else Invalid token
        S-->>C: 401 Unauthorized
    end
```

### Resource-level authorization

CurrentUserService resolves the authenticated user's identity
from the SecurityContext and retrieves the corresponding user
from PostgreSQL.

Ownership restrictions are enforced through database queries
rather than trusting user identifiers supplied by clients.

- Account retrieval and deposits require account ownership.
- Transfers require ownership of the source account.
- Transfers to accounts belonging to other users are permitted.
- Transfer history is accessible only to users who own either
  the source or destination account.
- Idempotency reservations and lookups are scoped to the
  authenticated user.

Unauthorized resource access returns HTTP 404 to avoid
disclosing the existence of another user's resources.

### Role-based access control (RBAC)

The application supports USER and ADMIN roles, represented as
Spring Security authorities in JWT access tokens.

Self-registered users are assigned the USER role.

Administrative routes under `/api/admin/**` require the ADMIN
role. Administrative functionality and granular permissions
are deferred to future milestones.

### Security configuration

- JWTs are signed using HS256.
- Signing secrets and database credentials are supplied through
  environment variables.
- HTTPS protects credentials and access tokens in transit.
- CSRF protection is disabled for the stateless, non-cookie-based
  authentication model.
- Test signing secrets are isolated from production configuration.

## Runtime Architecture

The Spring Boot application runs as a Docker-based Render Web Service and connects to managed PostgreSQL on Neon. Local development and automated integration tests use separate database environments.

GitHub Actions verifies the application through automated
builds and tests before integration into the main branch.

Flyway applies pending database migrations during application
startup. Deployments are currently triggered manually through
Render.

```mermaid
flowchart TD
    Dev[Developer] --> GitHub[GitHub Repository]
    GitHub --> CI[GitHub Actions CI]
    GitHub -->|Manual deployment| Render[Render - Spring Boot Docker Container]
    Client[API Client] -->|HTTPS and JWT| Render
    Render -->|PostgreSQL over TLS| Neon[(Neon PostgreSQL)]
```

## Design Limitations

- Deposits do not yet have independent history or idempotency protection.
- Transfer retry protection is limited to the idempotency retention window.
- Access tokens expire after 15 minutes; refresh token
  management and immediate token revocation are not implemented.
- Administrative operations and granular role permissions
  are not yet implemented.
- API rate limiting is not implemented.
- The current balance-and-transfer model is not a double-entry accounting ledger.
- List endpoints are not yet paginated.
- Lock-timeout handling and distributed cleanup coordination remain limited.
- The public health endpoint checks HTTP availability, not database health.

The system handles simulated funds and is intended as a portfolio project, not a production banking system.
