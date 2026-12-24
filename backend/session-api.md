# Session API (Sprint 2, SOC-01; Sprint 3, SOC-07)

All endpoints are POST under `/api/v1/auth`. Login, refresh and logout require
`X-Siyana-Client: web` or `X-Siyana-Client: mobile`. The [OpenAPI contract](../docs/openapi/auth.yml)
defines the payloads.

| Endpoint | Request | Success |
| --- | --- | --- |
| /login | JSON email and password | 200, accessToken; mobile also receives refreshToken |
| /refresh | Web: existing cookie (no body). Mobile: JSON refreshToken. | 200 with the same shape as login; both tokens rotate |
| /logout | Same credential transport as refresh | 204; the session is revoked and the web cookie is cleared |
| /password | Bearer access token, JSON currentPassword and newPassword | 204; the other sessions of the account are revoked |

Send the signed JWT as a Bearer credential. The backend validates its HS256 signature, issuer
(`urn:siyana:identity`), audience (`siyana-api`), validity dates, active session and account status.
Access tokens last 10 minutes, and refresh is bounded by the original 7-day session. A refresh
token that has been used can be presented again for two minutes after its first use, and replays
do not extend that window (ADR-025): if a refresh response is lost, the client retries with the
same token within that time and receives a new pair. Every pair issued from the same token stays
valid together, so when two refreshes run concurrently (for example two browser tabs),
the client keeps a working session whichever response it receives last. Once the client renews with
one of those newer tokens, the older token, the other pairs and their access tokens are rejected.
Logout accepts any refresh token issued for that session and
client so it still revokes the session if a refresh just rotated the credentials. The server keeps
token hashes in PostgreSQL.

Web keeps access tokens in memory and receives a Secure, HttpOnly, SameSite=Strict refresh
cookie scoped to the auth route. Serve web and API on the same origin over HTTPS; do not grant
untrusted origins CORS permission. The required custom header prevents ordinary cross-origin
form submissions. Mobile must keep its refresh token in OS-backed secure storage, and never log it.

Login and refresh responses carry `accountId`, the UUID of the session account. It never changes
across renewals of a session. The refresh cookie is shared by every browser tab and may belong to
another account after a sign-in in another tab, so web compares `accountId` before it uses a renewed
access token or calls logout (ADR-030). A successful web login revokes the session of the refresh
cookie it replaces, so a session overwritten by another sign-in does not stay valid without a
holder. A refused login revokes nothing.

Login and refresh responses also carry `passwordChangeRequired`. It is true while the account's
password is temporary: after an account creation or a password reset by an administrator, or for
the first administrator created at startup (ADR-034). Login still succeeds with a temporary
password, but every protected endpoint then answers HTTP 403 with `PASSWORD_CHANGE_REQUIRED` until
the password is changed through `/password`. Refresh and logout keep working.

`/password` serves both the forced change and a voluntary one. The session is checked before the
body is read. The new password must have 12 to 72 characters, at most 72 UTF-8 bytes, must not be
blank and must differ from the current one; otherwise the server answers HTTP 400 with
`PASSWORD_POLICY`. A wrong current password returns HTTP 400 with `CURRENT_PASSWORD_INVALID`.
Attempts count against the login limits of the account's email and the client address, so the
current password cannot be guessed faster here than at login; a success clears the account counter.
The change only applies if the verified password is still the stored one and the calling session is
still open, so a concurrent reset wins and the change returns 401. On success the password is no
longer temporary, every other session of the account is revoked, and the calling session stays
valid.

Rejected credentials and sessions return HTTP 401 with the Problem Detail code `SESSION_REJECTED`.
Login requires an email and a non-blank password of at most 72 UTF-8 bytes, both JSON strings.
The server trims and lowercases the email before checking its format and looking up the account.
Invalid login fields, missing client headers, unreadable request bodies and a mobile logout
without a refresh token return HTTP 400 with `INVALID_REQUEST`.
Password checks run outside any database transaction and take no lock on the account, so
concurrent attempts for one account do not queue behind each other or hold connections.
Login allows 20 attempts per client address and five attempts per normalized email from the same
client address, each in a 60-second window (ADR-023). A successful login clears that email's
counter for that address. Both limits apply before password verification and return HTTP 429 with
`LOGIN_THROTTLED` and `Retry-After: 60`. The client address is the peer address of the HTTP
connection. Behind a reverse proxy, configure trusted forwarded headers so that each client keeps
its own counter.
Unsupported content types, unsupported methods and other request errors return their HTTP status
with `INVALID_REQUEST`. Unexpected server failures return HTTP 500 with `INTERNAL_ERROR`, without
a stack trace.

Set `SIYANA_AUTH_SIGNING_KEY` from the deployment secret store to a Base64-encoded key of at least
32 random bytes. Use the same key across replicas. The application does not start without it.
Use the session's `refresh_until` column when purging expired sessions; deleting
a session cascades to its refresh-token hashes.

`SessionIntegrationTest` verifies the server-side portion of R11 and R31 with a fictional account
in an isolated PostgreSQL database. `TemporaryPasswordIntegrationTest` covers the SOC-07 part of R31:
temporary passwords, the forced change and resets. The full G5 scenarios are tracked in the
[test plan](../docs/test-plan.md).
