package com.workspaceba.service;

import com.workspaceba.dto.request.JiraProjectSelectionRequest;
import com.workspaceba.dto.response.*;
import com.workspaceba.entity.*;
import com.workspaceba.entity.enums.JiraSyncStatus;
import com.workspaceba.exception.JiraException;
import com.workspaceba.integration.jira.JiraClient;
import com.workspaceba.integration.jira.JiraIssueMapper;
import com.workspaceba.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.time.Instant;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class JiraProjectService {
    private final JiraConnectionService access;
    private final JiraConnectionRepository connections;
    private final JiraProjectRepository projects;
    private final JiraIssueRepository issues;
    private final JiraClient jira;

    @Transactional(noRollbackFor = JiraException.class)
    public List<JiraProjectResponse> select(Jwt jwt, String workspaceId, JiraProjectSelectionRequest request) {
        JiraConnectionService.requireManager(access.requireMember(jwt, workspaceId));
        access.lockWorkspace(workspaceId);
        Set<String> requested = new LinkedHashSet<>(request.jiraProjectIds());
        if (requested.size() != request.jiraProjectIds().size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Duplicate Jira project IDs are not allowed.");
        }
        JiraConnection connection = connections.findByWorkspaceId(workspaceId).orElse(null);
        if (connection == null && requested.isEmpty()) return List.of();
        List<JiraClient.ProjectDetails> details = new ArrayList<>();
        if (!requested.isEmpty()) {
            connection = access.requireConnected(workspaceId);
            String token = access.verifiedToken(connection);
            try {
                for (String projectId : requested) details.add(remoteProject(connection, token, projectId));
            } catch (JiraException exception) {
                access.markAuthenticationFailure(connection, exception);
                throw exception;
            }
        }
        // Validate every requested Space remotely before replacing the selection.
        List<JiraProject> stored = projects.findAllByJiraConnectionIdOrderByNameAscIdAsc(connection.getId());
        Map<String, JiraProject> byJiraId = stored.stream().collect(Collectors.toMap(JiraProject::getJiraProjectId, Function.identity()));
        for (JiraProject project : stored) project.setSyncEnabled(requested.contains(project.getJiraProjectId()));
        for (JiraClient.ProjectDetails detail : details) {
            JiraProject project = byJiraId.get(detail.id());
            if (project == null) {
                project = JiraProject.builder().jiraConnection(connection).jiraProjectId(detail.id()).build();
                stored.add(project);
            }
            applyMetadata(project, detail);
            project.setSyncEnabled(true);
        }
        projects.saveAllAndFlush(stored);
        return responses(projects.findAllByJiraConnectionIdOrderByNameAscIdAsc(connection.getId()));
    }

    public List<JiraProjectResponse> list(Jwt jwt, String workspaceId) {
        access.requireMember(jwt, workspaceId);
        return connections.findByWorkspaceId(workspaceId)
                .map(connection -> responses(projects.findAllByJiraConnectionIdOrderByNameAscIdAsc(connection.getId())))
                .orElseGet(List::of);
    }

    public JiraIssuePage issues(Jwt jwt, String workspaceId, String projectId, int page, int size) {
        access.requireMember(jwt, workspaceId);
        requireProject(workspaceId, projectId);
        var result = issues.findByJiraProjectId(projectId, PageRequest.of(page, size, Sort.by("issueKey").ascending().and(Sort.by("id"))));
        return new JiraIssuePage(result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages(),
                result.isLast(), result.getContent().stream().map(JiraIssueResponse::from).toList());
    }

    @Transactional(noRollbackFor = JiraException.class)
    public JiraSyncResponse syncSelected(Jwt jwt, String workspaceId) {
        JiraConnectionService.requireManager(access.requireMember(jwt, workspaceId));
        access.lockWorkspace(workspaceId);
        JiraConnection connection = access.requireConnected(workspaceId);
        List<JiraProject> selected = projects.findAllByJiraConnectionIdOrderByNameAscIdAsc(connection.getId()).stream()
                .filter(JiraProject::isSyncEnabled).toList();
        if (selected.isEmpty()) throw new JiraException(HttpStatus.CONFLICT, "JIRA_NO_PROJECTS_SELECTED", "Select at least one Jira Space before synchronizing.");
        Instant started = Instant.now();
        long deadline = System.nanoTime() + 60_000_000_000L;
        String token = access.verifiedToken(connection);
        List<JiraSyncResponse.ProjectResult> results = new ArrayList<>();
        JiraException stop = null;
        for (JiraProject project : selected) {
            project.setLastSyncAttemptAt(Instant.now());
            if (stop != null) {
                results.add(failed(project, stop));
                continue;
            }
            try {
                checkDeadline(deadline);
                JiraClient.ProjectDetails detail = remoteProject(connection, token, project.getJiraProjectId());
                List<JiraIssueMapper.Snapshot> fetched = fetchIssues(connection, token, project.getJiraProjectId(), deadline);
                // No issue is modified until every remote page is fetched and validated for this Space.
                applyMetadata(project, detail);
                var result = persistIssues(project, fetched);
                project.setLastSyncedAt(Instant.now());
                project.setSyncStatus(JiraSyncStatus.SUCCEEDED);
                project.setLastSyncError(null);
                projects.saveAndFlush(project);
                results.add(result);
            } catch (JiraException exception) {
                access.markAuthenticationFailure(connection, exception);
                results.add(failed(project, exception));
                if (Set.of("JIRA_AUTH_FAILED", "JIRA_ACCOUNT_INACTIVE", "JIRA_RATE_LIMITED", "JIRA_SYNC_TIMEOUT", "JIRA_UNAVAILABLE")
                        .contains(exception.getCode())) stop = exception;
            }
        }
        boolean allSucceeded = results.stream().allMatch(result -> "SUCCEEDED".equals(result.status()));
        boolean anySucceeded = results.stream().anyMatch(result -> "SUCCEEDED".equals(result.status()));
        if (allSucceeded) {
            connection.setLastSyncedAt(Instant.now());
            connections.saveAndFlush(connection);
        }
        return new JiraSyncResponse(allSucceeded ? "SUCCEEDED" : anySucceeded ? "PARTIAL_FAILURE" : "FAILED",
                started, Instant.now(), List.copyOf(results));
    }

    private List<JiraIssueMapper.Snapshot> fetchIssues(JiraConnection connection, String token, String projectId, long deadline) {
        Map<String, JiraIssueMapper.Snapshot> fetched = new LinkedHashMap<>();
        Set<String> cursors = new HashSet<>();
        String cursor = null;
        for (int page = 0; page < 100; page++) {
            checkDeadline(deadline);
            var remote = jira.issues(connection.getSiteUrl(), connection.getCloudId(), connection.getTokenType(),
                    connection.getJiraEmail(), token, projectId, cursor);
            if (remote == null || remote.issues() == null || remote.isLast() == null) throw invalidPagination();
            for (var item : remote.issues()) {
                var snapshot = JiraIssueMapper.map(item, projectId);
                if (fetched.putIfAbsent(snapshot.id(), snapshot) != null) throw invalidPagination();
            }
            if (fetched.size() > 10000) throw syncLimit();
            if (remote.isLast()) return List.copyOf(fetched.values());
            cursor = remote.nextPageToken();
            if (cursor == null || cursor.isBlank() || !cursors.add(cursor)) throw invalidPagination();
        }
        throw syncLimit();
    }

    private JiraSyncResponse.ProjectResult persistIssues(JiraProject project, List<JiraIssueMapper.Snapshot> snapshots) {
        Map<String, JiraIssue> existing = issues.findAllByJiraProjectId(project.getId()).stream()
                .collect(Collectors.toMap(JiraIssue::getJiraIssueId, Function.identity()));
        List<JiraIssue> changed = new ArrayList<>();
        int created = 0;
        int updated = 0;
        for (var snapshot : snapshots) {
            JiraIssue issue = existing.get(snapshot.id());
            if (issue == null) {
                issue = JiraIssue.builder().jiraProject(project).jiraIssueId(snapshot.id()).build();
                created++;
            } else {
                // Enhanced search is eventually consistent: do not replace a newer cached version with an older one.
                if (snapshot.updatedAt().isBefore(issue.getJiraUpdatedAt())) continue;
                if (issue.getSourcePayload().equals(snapshot.payload())) continue;
                updated++;
            }
            issue.setIssueKey(snapshot.key());
            issue.setParentJiraIssueId(snapshot.parentId());
            issue.setSummary(snapshot.summary());
            issue.setDescriptionText(snapshot.description());
            issue.setIssueType(snapshot.type());
            issue.setStatus(snapshot.status());
            issue.setJiraCreatedAt(snapshot.createdAt());
            issue.setJiraUpdatedAt(snapshot.updatedAt());
            issue.setSourcePayload(snapshot.payload());
            changed.add(issue);
        }
        issues.saveAllAndFlush(changed);
        return new JiraSyncResponse.ProjectResult(project.getId(), project.getJiraProjectId(), project.getProjectKey(),
                "SUCCEEDED", snapshots.size(), created, updated, null, null);
    }

    private JiraSyncResponse.ProjectResult failed(JiraProject project, JiraException exception) {
        project.setSyncStatus(JiraSyncStatus.FAILED);
        project.setLastSyncError(exception.getCode() + ": " + exception.getMessage());
        projects.saveAndFlush(project);
        return new JiraSyncResponse.ProjectResult(project.getId(), project.getJiraProjectId(), project.getProjectKey(),
                "FAILED", 0, 0, 0, exception.getCode(), exception.getMessage());
    }

    private JiraClient.ProjectDetails remoteProject(JiraConnection connection, String token, String projectId) {
        try {
            return jira.project(connection.getSiteUrl(), connection.getCloudId(), connection.getTokenType(),
                    connection.getJiraEmail(), token, projectId);
        } catch (JiraException exception) {
            if ("JIRA_SITE_NOT_FOUND".equals(exception.getCode())) {
                throw new JiraException(HttpStatus.UNPROCESSABLE_ENTITY, "JIRA_PROJECT_UNAVAILABLE", "A selected Jira Space is missing or no longer accessible.");
            }
            throw exception;
        }
    }

    private JiraProject requireProject(String workspaceId, String projectId) {
        return projects.findByIdAndJiraConnectionWorkspaceId(projectId, workspaceId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Jira project not found."));
    }

    private List<JiraProjectResponse> responses(List<JiraProject> values) {
        return values.stream().map(project -> JiraProjectResponse.from(project, issues.countByJiraProjectId(project.getId()))).toList();
    }
    private static void applyMetadata(JiraProject project, JiraClient.ProjectDetails details) {
        project.setProjectKey(details.key());
        project.setName(details.name());
        project.setDescription(details.description());
    }
    private static void checkDeadline(long deadline) {
        if (System.nanoTime() > deadline) throw new JiraException(HttpStatus.GATEWAY_TIMEOUT, "JIRA_SYNC_TIMEOUT", "Synchronization reached its time budget. Retry the selected Spaces.");
    }
    private static JiraException invalidPagination() {
        return new JiraException(HttpStatus.BAD_GATEWAY, "JIRA_INVALID_RESPONSE", "Jira returned invalid or repeated issue pagination. Previous cached issues were preserved.");
    }
    private static JiraException syncLimit() {
        return new JiraException(HttpStatus.UNPROCESSABLE_ENTITY, "JIRA_SYNC_LIMIT", "A Space exceeded the synchronous import limit of 100 pages or 10000 issues. Previous cached issues were preserved.");
    }
}
