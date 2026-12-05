# Workspace API — Swagger quick test

Restart the backend, then open http://localhost:8080/swagger-ui/index.html.
The **Workspaces** group contains four endpoints. No new environment variables
or database columns are required; the existing workspace tables are used.

## Authenticate

1. Execute `GET /api/auth/csrf`, then paste `token` into **Authorize → csrfToken**.
2. Execute `POST /api/auth/login` with a confirmed account.
3. Paste the returned `accessToken` into **Authorize → bearerAuth**, without `Bearer `.
4. Workspace requests only require bearerAuth. If the profile is missing,
   execute `POST /api/users/me/sync` first. Suspended profiles receive `403`.

## Create, list, read, update

Execute `POST /api/workspaces`:

```json
{
  "name": "BA Team",
  "description": "Requirement analysis for our product"
}
```

Expected: `201`, `Location: /api/workspaces/{id}`, and a response containing
`id`, `name`, `description`, `createdBy`, `role`, `createdAt`, `updatedAt`.
`createdBy` is the internal user ID; `role` is your current membership role.
Creation also adds you as OWNER in the same transaction. Neither identity nor
role is accepted from the request body.

- `GET /api/workspaces`: only your joined workspaces, newest first; `[]` if none.
- `GET /api/workspaces/{id}`: use the ID from creation.
- `PATCH /api/workspaces/{id}`: OWNER or ADMIN can update name/description.

Example partial update:

```json
{
  "name": "BA Team - Updated"
}
```

Omitted or null fields stay unchanged. `{"description":""}` clears the
description. `{}` or an all-null update returns `400`.
Name is trimmed, required on creation, cannot be blank, and has a 150-character
limit. Description is trimmed and has a 10,000-character limit.

## Verify isolation

1. With account A, create a workspace and keep its ID.
2. Login as account B, replace bearerAuth with B's accessToken.
3. List workspaces: A's workspace must not appear.
4. Read or patch A's workspace ID: both return `404` (same as an unknown ID).

MEMBER can read but receives `403` on update. Role comes from workspace_member
in the database, never from token metadata. Member invitation/role management
endpoints are outside this increment; OWNER behavior can be tested immediately.

## Automated checks

Run `./mvnw.cmd test` from backend. Workspace tests use H2 and mock authenticated
JWTs; they do not call Supabase, Jira, or Ollama or modify the configured live DB.
