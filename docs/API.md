# 🔌 API Reference

The Funds Transfer Service exposes REST endpoints for managing accounts, deposits, and transfers using simulated funds.

## Base URLs and authentication

- Local: `http://localhost:8080`
- Hosted: `https://fintech-ledger-8ges.onrender.com`

The API uses stateless JWT Bearer authentication.

User registration, login, and `GET /healthz` are public.
All financial endpoints require a valid access token.

Include the access token in the Authorization header:

`Authorization: Bearer <access_token>`

In Postman, select **Bearer Token** under Authorization
and provide the access token returned by the login endpoint.

Access tokens expire after 15 minutes. Users must log in
again to obtain a new token.

Use HTTPS for the hosted API and send JSON request bodies
with `Content-Type: application/json`.

Examples below use illustrative account IDs and balances.

## Endpoints

| Method | Path | Purpose | Authentication | Success status |
| --- | --- | --- | --- | --- |
| GET | `/healthz` | Basic application availability | Public | 200 |
| POST | `/api/auth/register` | Register a new user | Public | 201 |
| POST | `/api/auth/login` | Authenticate and obtain an access token | Public | 200 |
| POST | `/api/accounts` | Create an owned account with zero balance | JWT | 201 |
| GET | `/api/accounts` | List owned accounts | JWT | 200 |
| GET | `/api/accounts/{id}` | Retrieve an owned account | JWT | 200 |
| POST | `/api/accounts/{id}/deposits` | Deposit funds into an owned account | JWT | 200 |
| POST | `/api/transfers` | Transfer funds from an owned account | JWT | 201 |
| GET | `/api/transfers` | List participating transfers | JWT | 200 |
| GET | `/api/transfers/{id}` | Retrieve a participating transfer | JWT | 200 |

List endpoints return JSON arrays ordered by ID, or an empty array when no records exist. Pagination is not yet implemented. Account and transfer creation responses include a `Location` header identifying the resource.

## Request examples

### Register a user — POST /api/auth/register

```json
{
  "fullName": "Alice",
  "email": "alice@example.com",
  "password": "example-password-2026"
}
```
Response:

```json
{
  "id": 1,
  "fullName": "Alice",
  "email": "alice@example.com",
  "role": "USER",
  "createdAt": "2026-12-07T00:00:00Z"
}
```

### Login — POST /api/auth/login

```json
{
  "email": "alice@example.com",
  "password": "example-password-2026"
}
```

Response:

```json
{
  "accessToken": "<jwt_access_token>",
  "tokenType": "Bearer"
}
```

### Create an account — `POST /api/accounts`

```json
{
  "ownerName": "Alice"
}
```

Account response (also used by account retrieval and deposits):

```json
{
  "id": 1,
  "ownerName": "Alice",
  "balance": 0.0
}
```

### Deposit funds — `POST /api/accounts/1/deposits`

```json
{
  "amount": 500.0
}
```

Returns the updated account. Deposits currently have no idempotency protection; repeating a successful request adds funds again.

### Transfer funds — `POST /api/transfers`

Required header: `Idempotency-Key: demo-transfer-001`

```json
{
  "fromAccountId": 1,
  "toAccountId": 2,
  "amount": 100.0
}
```

Transfer response (also used by transfer retrieval):

```json
{
  "id": 1,
  "fromAccountId": 1,
  "toAccountId": 2,
  "amount": 100.0,
  "createdAt": "2026-11-25T00:00:00Z"
}
```

## Authorization

Resource access is determined by the authenticated user's identity,
rather than user identifiers supplied by the client.

| Operation | Authorization rule |
| --- | --- |
| Create account | Ownership is assigned to the authenticated user |
| Retrieve account | User must own the account |
| List accounts | Only owned accounts are returned |
| Deposit funds | User must own the target account |
| Transfer funds | User must own the source account |
| Retrieve transfer | User must own the source or destination account |
| List transfers | Only participating transfers are returned |

Unauthorized resource access returns `404 Not Found`
to avoid disclosing the existence of another user's resources.

Transfers to accounts owned by other users are permitted.

Role-based access restrictions are configured for administrative
routes, but administrative endpoints are not yet implemented.

## Validation and retry behavior

- Full names must not be blank or exceed 100 characters.
- Email addresses must be valid, unique, and no longer than 255 characters.
- Email addresses are normalized before storage.
- Passwords must contain between 15 and 64 characters and must not exceed BCrypt's 72-byte limit.
- Account owner names must not be blank or exceed 255 characters.
- Deposit and transfer amounts must be positive, with at most 17 integer digits and two decimal places.
- Sender and recipient IDs are required and must identify different existing accounts. The sender must have sufficient funds.
- Transfer idempotency keys must contain 1–128 characters, begin with an ASCII letter or digit, and contain only ASCII letters, digits, underscores or hyphens.
- Idempotency keys are scoped to the authenticated user. Different users may independently reuse the same key.
- Within the same user's scope, an identical retry with the same unexpired key returns the original transfer with `201 Created` without modifying balances. 
  Reusing the key with a different valid payload returns `409 Conflict`.
- Keys expire after 24 hours. Expired keys are rejected until cleanup removes them; a retry after removal may create another transfer.

## Error responses

Handled validation and business errors use the following JSON structure:

```json
{
  "status": 404,
  "error": "ACCOUNT_NOT_FOUND",
  "message": "Account not found: 999"
}
```

| Status | Error code                  | Reason                                                            |
| ------ | --------------------------- | ----------------------------------------------------------------- |
| 400    | `INVALID_PASSWORD`          | Password exceeds BCrypt's byte limit                              |
| 400    | `VALIDATION_ERROR`          | Invalid request fields or validated header values                 |
| 400    | `MISSING_HEADER`            | Required header missing                                           |
| 400    | `INVALID_ACCOUNT_TRANSFER`  | Sender and recipient are the same account                         |
| 401    | —                           | Missing or invalid authentication                                 |
| 401    | `INVALID_CREDENTIALS`       | Login credentials are incorrect                                   |
| 403    | —                           | Insufficient role permissions                                     |
| 404    | `ACCOUNT_NOT_FOUND`         | Account does not exist or is not accessible                       |
| 404    | `TRANSFER_RECORD_NOT_FOUND` | Transfer does not exist or is not accessible                      |
| 409    | `EMAIL_ALREADY_EXISTS`      | Email is already registered                                       |                                          
| 409    | `INSUFFICIENT_FUNDS`        | Sender has insufficient balance                                   |
| 409    | `IDEMPOTENCY_CONFLICT`      | Key conflicts with request data or has expired but remains stored |

Request body validation errors may include a `fieldErrors`
object containing field-specific validation messages.

Authentication and authorization failures handled directly
by Spring Security are not guaranteed to use the business
error JSON format.