# Session API (Sprint 2, SOC-01)

All three endpoints are POST under `/api/v1/auth`. Send `X-Siyana-Client: web` or
`X-Siyana-Client: mobile`. The [OpenAPI contract](../docs/openapi/auth.yml) defines the payloads.

| Endpoint | Request | Success |
| --- | --- | --- |
| /login | JSON email and password | 200, accessToken; mobile also receives refreshToken |
| /refresh | Web: existing cookie (no body). Mobile: JSON refreshToken. | 200 with the same shape as login; both tokens rotate |
| /logout | Same credential transport as refresh | 204; the session is revoked and the web cookie is cleared |

Send the signed JWT as a Bearer credential. The backend validates its HS256 signature, issuer
(`urn:siyana:identity`), audience (`siyana-api`), validity dates, active session and account status.
Access tokens last 10 minutes, and refresh is bounded by the original 7-day session. Only the latest
refresh token can renew a session. Logout accepts any refresh token issued for that session and
client so it still revokes the session if a refresh just rotated the credentials. The server keeps
token hashes in PostgreSQL.

Web keeps access tokens in memory and receives a Secure, HttpOnly, SameSite=Strict refresh
cookie scoped to the auth route. Serve web and API on the same origin over HTTPS; do not grant
untrusted origins CORS permission. The required custom header prevents ordinary cross-origin
form submissions. Mobile must keep its refresh token in OS-backed secure storage, and never log it.

Rejected credentials and sessions return HTTP 401 with the Problem Detail code `SESSION_REJECTED`.
Login requires an email and a non-blank password of at most 72 UTF-8 bytes, both JSON strings.
The server trims and lowercases the email before checking its format and looking up the account.
Invalid login fields, missing client headers and unreadable request bodies return HTTP 400
with `INVALID_REQUEST`.
Login allows five attempts per normalized email in a 60-second window. A successful login clears
that email's counter. A shared limit of 120 requests per 60-second window caps password checks
across email addresses. Both limits apply before password verification and return HTTP 429 with
`LOGIN_THROTTLED` and `Retry-After: 60`.

Set `SIYANA_AUTH_SIGNING_KEY` from the deployment secret store to a Base64-encoded key of at least
32 random bytes. Use the same key across replicas. A process without a configured key generates
one at startup for single-instance development. Restarting that process requires clients to refresh
their access tokens. Use the session's `refresh_until` column when purging expired sessions; deleting
a session cascades to its refresh-token hashes.

`SessionIntegrationTest` verifies the server-side portion of R11 and R31 with a fictional account
in an isolated PostgreSQL database. The full G5 scenarios are tracked in the
[test plan](../docs/test-plan.md).
