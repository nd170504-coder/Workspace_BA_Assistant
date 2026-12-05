# Backend-managed Supabase Auth

The frontend calls Spring Boot for register/login/refresh/logout.
Spring Boot calls Supabase Auth with the project's publishable key.
Supabase owns passwords, email confirmation and session tokens.
The local app.user table stores the application profile, not a password.

## Configuration

Load .env through the IntelliJ Run Configuration. Required auth variables:

- SUPABASE_URL=https://YOUR_PROJECT_REF.supabase.co (no trailing slash)
- SUPABASE_PUBLISHABLE_KEY=sb_publishable_...
- FRONTEND_URL=http://localhost:5173 (default)
- AUTH_COOKIE_SECURE=false for local HTTP; true for HTTPS deployments
- AUTH_COOKIE_SAME_SITE=Lax (default)

Keep the existing SUPABASE_DB_* variables. Never use service_role, an admin secret
or a JWT signing secret for these user auth calls. No extra frontend Supabase SDK
or frontend Supabase key is needed for this implementation.

Supabase Email sign-in and Confirm email must be enabled.
The current signup redirect is FRONTEND_URL/auth/callback; add it to Supabase's
allowed redirect URLs. This frontend route is not implemented yet.
The callback should remove any URL fragment/query credentials immediately and
show confirmation status, then send the user to login. Do not store tokens from
an email-confirmation URL; this flow obtains its session by logging in through BE.

Reload Maven if needed and restart BE after changing environment variables.
Missing publishable key returns 503 AUTH_NOT_CONFIGURED from auth operations.
No real Supabase requests are made at application startup.

## Endpoints

| Method | Path | Input / purpose |
| --- | --- | --- |
| GET | /api/auth/csrf | Obtain CSRF token and matching cookie |
| POST | /api/auth/register | JSON: email, password, displayName |
| POST | /api/auth/login | JSON: email, password |
| POST | /api/auth/refresh | Refresh cookie, no JSON body |
| POST | /api/auth/logout | Refresh cookie, no JSON body; local session only |
| GET | /api/users/me | Bearer access token; read profile |
| POST | /api/users/me/sync | Bearer token; optional profile provisioning |

All POST /api/auth/* calls require the matching CSRF cookie and X-XSRF-TOKEN header.
Auth POST endpoints do not require an access token. Do not add a stale Bearer
header to them: the resource-server filter will reject an invalid header even
when the endpoint is public.

## Browser request sequence

Use the same hostname consistently: localhost for both FE and BE.

```javascript
const API = "http://localhost:8080";

const csrfResponse = await fetch(API + "/api/auth/csrf", {
  credentials: "include"
});
if (!csrfResponse.ok) throw new Error("Could not initialize authentication");
const csrf = await csrfResponse.json();

// Use this helper for register, login, refresh and logout.
async function authPost(path, body) {
  return fetch(API + "/api/auth/" + path, {
    method: "POST",
    credentials: "include",
    headers: {
      [csrf.headerName]: csrf.token,
      ...(body ? { "Content-Type": "application/json" } : {})
    },
    ...(body ? { body: JSON.stringify(body) } : {})
  });
}

const registered = await authPost("register", {
  email: "YOUR_EMAIL",
  password: "YOUR_PASSWORD",
  displayName: "Your name"
});
// 202: display the returned message. If confirmation is required,
// confirm email before calling login.

const loggedIn = await authPost("login", {
  email: "YOUR_EMAIL",
  password: "YOUR_PASSWORD"
});
if (!loggedIn.ok) throw new Error("Login failed");
let session = await loggedIn.json();
// session = { accessToken, tokenType, expiresIn, user }
// Keep accessToken in memory, not localStorage.

const profile = await fetch(API + "/api/users/me", {
  headers: { Authorization: "Bearer " + session.accessToken }
});

const refreshed = await authPost("refresh");
if (refreshed.ok) session = await refreshed.json();

const loggedOut = await authPost("logout");
session = null; // Clear client memory even when the provider reports an outage.
```

After a page reload, fetch /csrf again and call /refresh to restore the access
token from the HttpOnly refresh cookie. If refresh returns 401, show login.
Coordinate refresh requests in the frontend to avoid simultaneous rotations.

The same flow works in Postman with its cookie jar:
GET /csrf, copy the token from its JSON response, then POST with X-XSRF-TOKEN.
There is no need to read or paste the refresh token.

## Session behavior

Login and refresh verify Supabase's ES256 access token and provision/find the
local user by the verified sub claim before returning success.
The response body never includes a refresh token.
The workspaceba_refresh cookie is HttpOnly, host-only, SameSite=Lax by default,
and restricted to /api/auth. Its browser lifetime defaults to 30 days; Supabase
session expiration policies still apply.
Refresh rotates the cookie. Logout clears it and asks Supabase to revoke the
current session using scope=local. Other device sessions remain signed in.

The CSRF cookie is also HttpOnly; FE obtains the masked token through /csrf JSON.
Spring Security validates the header against the cookie. CORS permits only
FRONTEND_URL and allows credentials.

For HTTPS deployment set AUTH_COOKIE_SECURE=true. If FE and BE are on different
sites, SameSite=None also requires Secure=true; prefer a same-site deployment.
CSRF and exact-origin CORS remain required.

If logout cannot reach Supabase, the local cookie is cleared but the API returns
503: remote session revocation is not confirmed.
Already-issued access tokens can remain valid until their expiry. Immediate
revocation checks/denylisting are not part of this implementation.

## Profile and authorization

Internal user.id remains a generated UUID string.
user.supabase_user_id is unique and stores the verified Supabase identity.
Email alone is never used to attach an existing profile to a different identity.
Existing unlinked profiles with the same email return 409 and need explicit
linking later. Existing profile fields are not overwritten from token metadata.
Suspended users are rejected by profile provisioning/reading; future business
services must also enforce active account and workspace membership.
Workspace roles come from workspace_member, never user_metadata.

## Errors

Errors use ProblemDetail. Auth failures include a code property:

- 400: request validation / REGISTRATION_FAILED
- 401: INVALID_CREDENTIALS / SESSION_REQUIRED / SESSION_EXPIRED
- 403: EMAIL_NOT_CONFIRMED, suspended account or invalid/missing CSRF
- 409: conflicting local profile
- 429: AUTH_RATE_LIMITED
- 502: AUTH_INVALID_RESPONSE / AUTH_INVALID_TOKEN
- 503: AUTH_NOT_CONFIGURED / AUTH_UNAVAILABLE

Passwords, refresh tokens and provider response bodies are not returned in errors.
GET /actuator/health is public; business endpoints require Bearer authentication.

## Verification

Run ./mvnw.cmd test. The suite uses H2, a local JWKS server and mock Supabase HTTP.
It does not load .env, send confirmation emails or alter Supabase data.
Real signup/login should be verified next using a user-controlled test account.

## References

- https://supabase.com/docs/guides/auth/signout
- https://github.com/supabase/auth/blob/master/openapi.yaml
- https://docs.spring.io/spring-security/reference/servlet/exploits/csrf.html

## Swagger UI

Dependency: springdoc-openapi-starter-webmvc-ui 3.2.1 (Spring Boot 4 compatible).
Reference: https://springdoc.org/#what-is-the-compatibility-matrix-of-springdoc-openapi-with-spring-boot

After reloading Maven and restarting BE, open:
http://localhost:8080/swagger-ui.html

1. Expand Authentication and execute GET /api/auth/csrf.
2. Copy token from the JSON response. The browser keeps the HttpOnly CSRF cookie.
3. Click Authorize. Paste this token into csrfToken and authorize it.
   Do not enter a Bearer token yet.
4. Execute POST /api/auth/register using an email you control, a password of at
   least 8 characters, and displayName. Confirm email, then return to Swagger.
   The frontend callback page is not built yet; a localhost:5173 page error after
   clicking a valid confirmation link does not by itself mean confirmation failed.
   Check the email-confirmed status in Supabase Authentication if needed.
5. Execute POST /api/auth/login with email and password.
6. Copy accessToken from the login response. Click Authorize and paste only that
   token into bearerAuth, without the Bearer prefix.
7. Execute GET /api/users/me to verify the profile.
8. POST /api/auth/refresh and /logout use browser-managed cookies and csrfToken.
   After refresh, replace bearerAuth with the new accessToken.
   After logout, clear bearerAuth in Swagger's Authorize dialog yourself.

Only the auth POST operations use the csrfToken scheme. User APIs use bearerAuth.
Swagger does not try to read the HttpOnly CSRF cookie: its built-in cookie-to-header
CSRF feature stays off. The value from /csrf JSON is the masked header token.

Use the same browser tab and hostname throughout. If the CSRF cookie is lost or
an auth POST returns 403 before reaching the controller, execute GET /csrf again
and replace csrfToken in Authorize.
Authorizations are not persisted across a Swagger page reload.

The public documentation routes are /swagger-ui.html, /swagger-ui/** and
/v3/api-docs/**. Business APIs remain authenticated.
