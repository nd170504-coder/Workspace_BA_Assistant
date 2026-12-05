# Jira connection — Swagger test

This increment connects one Jira Cloud site to a Workspace, checks credentials,
reads connection status, disconnects, and lists Jira Spaces (called projects in
the REST API). For selecting Spaces and importing their issues, continue with
[JIRA_PROJECTS_API.md](JIRA_PROJECTS_API.md). API tokens are for
local integration testing; a distributed app should use Atlassian OAuth 2.0 (3LO).

## Configuration

Set `JIRA_TOKEN_ENCRYPTION_KEY` in `backend/.env` and load it through your IntelliJ
Run Configuration, as with the existing environment variables. Spring Boot does
not automatically load `.env`.

Generate a Base64-encoded key from 32 random bytes in PowerShell if needed:

```powershell
[Convert]::ToBase64String([System.Security.Cryptography.RandomNumberGenerator]::GetBytes(32))
```

Keep this value private and stable across restarts. It encrypts stored tokens
with AES-256-GCM, using a fresh nonce and binding ciphertext to the Workspace ID.
Changing/loss of the key requires restoring it or reconnecting Jira. The key is
not the Jira API token. Do not put either value in VITE variables or commit them.

If the key is missing/invalid, connecting returns `503 JIRA_NOT_CONFIGURED`;
authentication and Workspace endpoints still work.

The existing `ddl-auto: update` setting adds the credential fields and the
one-connection-per-workspace unique constraint when BE restarts. No tables or
project data are deleted. If manually seeded data already has multiple
`app.jira_connection` rows for the same workspace, reconcile those rows before
applying the unique constraint; this increment does not delete old records.

## Authenticate in Swagger

1. Restart BE with the updated environment.
2. Open http://localhost:8080/swagger-ui/index.html.
3. Execute `GET /api/auth/csrf`; put the returned token in **Authorize → csrfToken**.
4. Execute `POST /api/auth/login` and put its `accessToken` in **bearerAuth**.
5. Create a Workspace or list existing ones; copy its `id`.

All endpoints below require the application's bearer token. Jira credentials
belong only in the connect request body. You must be an active Workspace member;
OWNER/ADMIN manage the connection, MEMBER may read status and available Spaces.

## Connect

Under **Jira connections**, execute:

`PUT /api/workspaces/{workspaceId}/jira-connection`

```json
{
  "siteUrl": "https://your-team.atlassian.net",
  "email": "your-atlassian-email@example.com",
  "apiToken": "paste-your-jira-token-here",
  "tokenType": "UNSCOPED"
}
```

Use the root site URL without `/jira/...`, port, query or fragment. Only HTTPS
Jira Cloud hosts of the form `<site>.atlassian.net` are accepted; Data Center and
custom domains are outside this increment. Redirects are never followed.

The email must belong to the Atlassian account that created the API token. It may
be different from your BA Assistant login email. Create your token at
https://id.atlassian.com/manage-profile/security/api-tokens.

- `UNSCOPED` (default): token created without scopes; calls the site directly.
- `SCOPED`: token created with scopes; calls the fixed Atlassian API gateway.
  Select read scopes for the endpoints below. Where classic scopes are offered,
  these are `read:jira-user` and `read:jira-work`. If selecting granular scopes,
  consult the endpoint references below for their complete current lists.

BE discovers `cloudId` via `/_edge/tenant_info`, then authenticates with
`/rest/api/3/myself`. Success is `200` with `status: CONNECTED`, site metadata
and `lastVerifiedAt`. Neither plaintext nor encrypted tokens appear in responses.

Repeat PUT for the same site to replace/reconnect credentials. Failed verification
preserves the existing connection. A different site returns `409 JIRA_SITE_CONFLICT`;
use another Workspace. The same site may be connected to multiple Workspaces.

## Read status and Spaces

- `GET /api/workspaces/{workspaceId}/jira-connection`: saved status; no Jira call.
  Before any connection it returns `200` with `DISCONNECTED` and null metadata.
  `lastVerifiedAt` is historical; this endpoint does not guarantee live validity.
- `GET /api/workspaces/{workspaceId}/jira-connection/spaces?startAt=0&maxResults=50`:
  verifies the stored identity and reads one page of Spaces visible to that account.
  Increase `startAt` by the returned `maxResults` until `isLast` is true.
  `maxResults` must be 1–100; `startAt` must be nonnegative.

Example Space response:

```json
{
  "startAt": 0,
  "maxResults": 50,
  "total": 1,
  "isLast": true,
  "values": [
    {"id": "10001", "key": "BADEMO", "name": "BA Assistant Demo", "projectTypeKey": "software"}
  ]
}
```

Members share the connection selected by their Workspace's OWNER/ADMIN; Jira
results use that connected Atlassian account, not each member's personal Jira
account. A successful empty page means that account has no visible matching
Spaces. Listing available Spaces does not import projects. Use the separate
selection and sync endpoints to save chosen Spaces and their issues.

## Disconnect

`DELETE /api/workspaces/{workspaceId}/jira-connection` → `204`.

OWNER/ADMIN only; repeatable. Erases stored token/email/account ID and marks the
connection DISCONNECTED. Site metadata remains for reconnecting the same site.
This does not revoke the API token at Atlassian or remove any Jira data.

## Errors

| Status / code | Meaning |
| --- | --- |
| 400 / validation errors | Invalid input, pagination or site root URL |
| 401 | BA Assistant bearer token is missing/expired |
| 403 | Suspended account or insufficient Workspace role |
| 404 | Workspace missing or current user is not a member |
| 409 JIRA_NOT_CONNECTED | Connect/reconnect before listing Spaces |
| 409 JIRA_SITE_CONFLICT | Workspace already belongs to another Jira site |
| 422 JIRA_AUTH_FAILED | Jira rejected email/token; check expiry and token type |
| 403 JIRA_ACCESS_DENIED | Jira account permission or token scopes insufficient |
| 429 JIRA_RATE_LIMITED | Wait before retrying |
| 502 JIRA_INVALID_RESPONSE | Unexpected Jira response |
| 502/503 JIRA_UNAVAILABLE | Upstream failure or timeout |
| 503 JIRA_NOT_CONFIGURED | Encryption key missing/invalid |
| 503 JIRA_CREDENTIALS_UNAVAILABLE | Stored credentials cannot be decrypted |

A revoked/expired stored token detected when listing Spaces clears the token and
persists `REAUTH_REQUIRED`. Repeat PUT with a valid token to reconnect. Permission
errors, rate limits and network failures do not erase a working credential.
Jira failures never become an application-authentication `401`.

## Validation

Run `./mvnw.cmd test` from backend. Tests use H2 and mocked Jira HTTP/client
responses; they do not connect to live Supabase or Jira or create real API tokens.

## Atlassian references

- [API token types and gateway URLs](https://support.atlassian.com/atlassian-account/docs/manage-api-tokens-for-your-atlassian-account/)
- [Cloud ID discovery](https://support.atlassian.com/jira/kb/retrieve-my-atlassian-sites-cloud-id/)
- [Current user and required scopes](https://developer.atlassian.com/cloud/jira/platform/rest/v3/api-group-myself/#api-rest-api-3-myself-get)
- [Paginated projects/Spaces and required scopes](https://developer.atlassian.com/cloud/jira/platform/rest/v3/api-group-projects/#api-rest-api-3-project-search-get)
