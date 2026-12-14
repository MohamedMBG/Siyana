# Session API (Sprint 2, SOC-01)

All three endpoints are POST under /api/v1/auth. Send X-Siyana-Client: web or mobile.

| Endpoint | Request | Success |
| --- | --- | --- |
| /login | JSON email and password | 200, accessToken; mobile also receives refreshToken |
| /refresh | Web: existing cookie (no body). Mobile: JSON refreshToken. | 200 with the same shape as login; both tokens rotate |
| /logout | Same credential transport as refresh | 204; the session is revoked and the web cookie is cleared |

Send the access token as a Bearer credential. The backend checks expiry, account status and
session revocation before returning an account ID. Endpoint authorization by object/site still
belongs to the resource being accessed. Access tokens last 10 minutes, and refresh is bounded by
the original 7-day session. Neither token is persisted in clear text by the server.

Web keeps access tokens in memory and receives a Secure, HttpOnly, SameSite=Strict refresh
cookie scoped to the auth route. Serve web and API on the same origin over HTTPS; do not grant
untrusted origins CORS permission. The required custom header prevents ordinary cross-origin
form submissions. Mobile must keep its refresh token in OS-backed secure storage, and never log it.

An invalid or disabled account gets HTTP 401 with a Problem Detail. Account onboarding is
not part of this API; the integration test provisions a fictional user and an isolated database.
Before public exposure, configure request rate limiting for the login endpoint and a session
retention policy. No test proves mobile offline restoration or sync authorization yet (R04/R05).
