# Select Jira Spaces and synchronize tickets

First connect Jira using [JIRA_SETUP.md](JIRA_SETUP.md). Restart BE after updating
code; no new environment variables are needed. Existing Jira credentials and the
encryption key are reused. Hibernate's existing `ddl-auto: update` adds fields
`sync_enabled`, `sync_status`, `last_sync_attempt_at`, `last_sync_error` to
`app.jira_project`; existing rows default to enabled / NOT_SYNCED.

## Swagger test sequence

Open http://localhost:8080/swagger-ui/index.html and select **Jira projects**.
Use the BA Assistant bearer access token. OWNER/ADMIN may select/sync; MEMBER
may read saved Spaces/issues. Non-members receive 404; suspended accounts 403.

Base path: `/api/workspaces/{workspaceId}/jira-projects`.

1. Call the existing live `GET /api/workspaces/{workspaceId}/jira-connection/spaces`.
   Copy numeric `values[].id` for the Spaces you want, for example `10001`.

2. `PUT .../jira-projects/selection` with:

   ```json
   {
     "jiraProjectIds": ["10001", "10002"]
   }
   ```

   Send the **complete desired selection**, max 20 distinct numeric Jira IDs.
   These are upstream IDs, not keys like SALES or local database UUIDs.
   BE verifies the account and every requested Space before changing choices.
   Invalid/inaccessible Spaces preserve the previous selection. Names, keys and
   descriptions come from Jira. Selected Spaces are saved to `jira_project`;
   tickets are not fetched until step 3.

   Omitted saved Spaces become `syncEnabled: false`; their existing data remains.
   `{"jiraProjectIds":[]}` pauses all, even if Jira has been disconnected.

3. `POST .../jira-projects/sync` with **no body**.

   The request waits for completion. It reads all enabled Spaces, fetches every
   page of visible issues, and upserts into `jira_issue`. Example:

   ```json
   {
     "status": "SUCCEEDED",
     "startedAt": "2026-12-05T12:00:00Z",
     "completedAt": "2026-12-05T12:00:05Z",
     "projects": [
       {
         "projectId": "LOCAL-PROJECT-UUID",
         "jiraProjectId": "10001",
         "key": "SALES",
         "status": "SUCCEEDED",
         "fetched": 5,
         "created": 5,
         "updated": 0,
         "errorCode": null,
         "errorMessage": null
       }
     ]
   }
   ```

   Inspect the body even for HTTP 200: overall status is `SUCCEEDED`,
   `PARTIAL_FAILURE` or `FAILED`. Each result is SUCCEEDED or FAILED. Permission
   failure in one Space allows others to continue. Invalid credentials, rate
   limits, unavailable Jira or timeout stop further remote requests; remaining
   Spaces are reported failed with that reason. Initial identity-check failure
   returns a top-level error instead of a results body.

4. `GET .../jira-projects` reads saved selected **and paused** Spaces:

   | Field | Meaning |
   | --- | --- |
   | id | Local UUID used to read cached issues |
   | jiraProjectId | Upstream numeric Jira ID used for selection |
   | key, name, description | Metadata from Jira |
   | syncEnabled | Included in the next sync |
   | syncStatus | NOT_SYNCED / SUCCEEDED / FAILED |
   | issueCount | Total retained local issue count |
   | lastSyncAttemptAt | Last synchronization attempt |
   | lastSyncedAt | Last successful synchronization |
   | lastSyncError | Last safe error message/code |

5. `GET .../jira-projects/{projectId}/issues?page=0&size=20`.

   Use the **local UUID** from step 4. Returns `page`, `size`, `totalElements`,
   `totalPages`, `last`, `content`. Size is 1–100, page starts at 0. Sort order is
   issue key then local ID. Issues contain IDs, key, summary, description text,
   type, status, parent Jira issue ID, Jira timestamps and local sync time.
   Raw source JSON and credentials are not exposed.

## Data behavior

- Repeated synchronization preserves local project/issue IDs and updates by
  upstream issue ID inside each saved project. Unchanged issues are not rewritten;
  older upstream versions do not replace newer cached versions.
- All visible types are imported: Epic, Story, Task, Bug, Subtask and custom types.
  Parent IDs preserve relationships even if a parent is not visible.
- ADF rich-text descriptions are extracted to text with paragraph breaks. Requested
  source fields are also stored in JSON for future analysis.
- Deselection pauses sync. Reselecting resumes using the same saved records.
- Different Workspaces can independently select the same Space on one Jira site;
  cached project/issue rows remain separate.
- Every page for a Space is fetched and validated before modifying its issues.
  Remote failure preserves that Space's old cache and successful timestamp, and
  records FAILED plus the attempt error. Successful Spaces are committed even if
  another has a remote failure. Unexpected database errors roll back the entire
  request; database commits are not independent per project.
- Missing issues are **not automatically deleted**: they may be moved, hidden,
  deleted or absent from Jira's eventually consistent search. This is a retained
  cache, not a deletion mirror. `issueCount` may exceed the currently visible count.
- Cached data remains readable after pausing/disconnecting. Revoked credentials
  mark the connection REAUTH_REQUIRED; reconnect before syncing again.

This increment is synchronous, with a shared 60-second fetch budget plus an
in-flight HTTP call, and a cap of 100 pages / 10000 issues per Space. Exceeding a
limit fails that Space without replacing its cache. Workspace locks serialize
selection, sync and credential changes. A background-job flow can be added later
for larger sites; allow a sufficiently long client timeout when testing.

## Additional errors

| Code | Meaning |
| --- | --- |
| JIRA_NO_PROJECTS_SELECTED (409) | Select at least one Space |
| JIRA_PROJECT_UNAVAILABLE (422) | Selected Space missing/inaccessible |
| JIRA_INVALID_PROJECT_ID (400) | Numeric upstream ID required |
| JIRA_QUERY_FAILED (502) | Jira rejected the search request |
| JIRA_INVALID_RESPONSE (502) | Invalid fields, project mismatch or repeated pagination |
| JIRA_SYNC_TIMEOUT | Shared fetch budget exhausted |
| JIRA_SYNC_LIMIT | Synchronous page/issue cap exceeded |

For per-Space failures, read `projects[].errorCode` in the HTTP 200 response.
Existing connection errors from JIRA_SETUP.md still apply.

## Verification and references

Run `./mvnw.cmd test` from backend. Tests use H2 and mocked Jira HTTP/client
responses, never live Jira or Supabase. Live PostgreSQL schema updates are not
performed by these tests.

- [Jira get project](https://developer.atlassian.com/cloud/jira/platform/rest/v3/api-group-projects/#api-rest-api-3-project-projectidorkey-get)
- [Enhanced JQL search](https://developer.atlassian.com/cloud/jira/platform/rest/v3/api-group-issue-search/#api-rest-api-3-search-jql-post)

BE uses `/rest/api/3/search/jql`, not the old search endpoint being removed.
Scoped tokens also need read scopes for these endpoints.
