package com.workspaceba.controller;

import com.workspaceba.entity.*;
import com.workspaceba.entity.enums.*;
import com.workspaceba.exception.JiraException;
import com.workspaceba.integration.jira.JiraClient;
import com.workspaceba.integration.jira.JiraTokenCipher;
import com.workspaceba.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;
import java.util.*;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class JiraProjectControllerTest {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired WorkspaceRepository workspaces;
    @Autowired WorkspaceMemberRepository members;
    @Autowired JiraConnectionRepository connections;
    @Autowired JiraProjectRepository projects;
    @Autowired JiraIssueRepository issues;
    @Autowired JiraTokenCipher cipher;
    @MockitoBean JiraClient jira;
    private User owner;
    private User other;
    private Workspace workspace;
    private JiraConnection connection;

    @BeforeEach
    void setUp() {
        owner = user();
        other = user();
        workspace = workspaces.saveAndFlush(Workspace.builder().name("Sales").createdBy(owner).build());
        members.saveAndFlush(WorkspaceMember.builder().workspace(workspace).user(owner).role(WorkspaceRole.OWNER).build());
        connection = connections.saveAndFlush(JiraConnection.builder().workspace(workspace).connectedBy(owner)
                .siteUrl("https://demo.atlassian.net").cloudId("a42d707c-ab93-4456-a6ac-99c5fd841650")
                .jiraEmail("jira@example.com").jiraAccountId("jira-account").tokenType(JiraTokenType.UNSCOPED)
                .encryptedApiToken(cipher.encrypt("secret-token", workspace.getId())).status(ConnectionStatus.CONNECTED).build());
    }
    private User user() {
        String id = UUID.randomUUID().toString();
        return users.saveAndFlush(User.builder().supabaseUserId(id).email(id + "@example.com").displayName("Tester").build());
    }
    private String path() { return "/api/workspaces/" + workspace.getId() + "/jira-projects"; }
    private JiraClient.ProjectDetails details(String id) { return new JiraClient.ProjectDetails(id, "P" + id, "Space " + id, "Description"); }
    private void stubAccess() {
        when(jira.verify(anyString(), anyString(), any(), anyString(), anyString())).thenReturn("jira-account");
        when(jira.project(anyString(), anyString(), any(), anyString(), anyString(), anyString()))
                .thenAnswer(invocation -> details(invocation.getArgument(5)));
    }
    private void select(String body) throws Exception {
        mvc.perform(put(path() + "/selection").with(jwt().jwt(t -> t.subject(owner.getSupabaseUserId())))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk());
    }
    private JiraProject saved(String upstreamId) {
        return projects.findAllByJiraConnectionIdOrderByNameAscIdAsc(connection.getId()).stream()
                .filter(project -> upstreamId.equals(project.getJiraProjectId())).findFirst().orElseThrow();
    }
    private JiraClient.RemoteIssue remoteIssue(String projectId, String id, String type, String parent, String summary) {
        Map<String, Object> fields = new HashMap<>(Map.of("project", Map.of("id", projectId), "summary", summary,
                "issuetype", Map.of("name", type), "status", Map.of("name", "To Do"),
                "created", "2026-12-05T12:00:00.000+0000", "updated", "2026-12-05T13:00:00Z",
                "description", Map.of("type", "doc", "content", List.of(Map.of("type", "paragraph", "content",
                        List.of(Map.of("type", "text", "text", "Business rule: stock must be available.")))))));
        if (parent != null) fields.put("parent", Map.of("id", parent));
        return new JiraClient.RemoteIssue(id, "P" + projectId + "-" + id, fields);
    }
    private void stubPage(String project, String cursor, JiraClient.IssueSearchPage response) {
        when(jira.issues(anyString(), anyString(), any(), anyString(), anyString(), eq(project), nullable(String.class)))
                .thenAnswer(invocation -> {
                    String requested = invocation.getArgument(6);
                    if (Objects.equals(requested, cursor)) return response;
                    throw new AssertionError("Unexpected page cursor");
                });
    }

    @Test
    void endpointsRequireAuthentication() throws Exception {
        mvc.perform(get(path())).andExpect(status().isUnauthorized());
        mvc.perform(put(path() + "/selection").contentType(MediaType.APPLICATION_JSON).content("{\"jiraProjectIds\":[]}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post(path() + "/sync")).andExpect(status().isUnauthorized());
        mvc.perform(get(path() + "/unknown/issues")).andExpect(status().isUnauthorized());
        verifyNoInteractions(jira);
    }

    @Test
    void selectionIsReplacedAndPausedProjectsKeepTheirLocalIdentity() throws Exception {
        stubAccess();
        select("{\"jiraProjectIds\":[\"10001\",\"10002\"]}");
        String localId = saved("10001").getId();
        select("{\"jiraProjectIds\":[\"10002\"]}");
        assertFalse(saved("10001").isSyncEnabled());
        assertTrue(saved("10002").isSyncEnabled());
        select("{\"jiraProjectIds\":[\"10001\"]}");
        assertEquals(localId, saved("10001").getId());
        select("{\"jiraProjectIds\":[]}");
        assertTrue(projects.findAllByJiraConnectionIdOrderByNameAscIdAsc(connection.getId()).stream().noneMatch(JiraProject::isSyncEnabled));
        verify(jira, never()).issues(anyString(), anyString(), any(), anyString(), anyString(), anyString(), any());
    }

    @Test
    void invalidOrUnavailableSelectionDoesNotPartiallyReplacePreviousChoices() throws Exception {
        stubAccess();
        select("{\"jiraProjectIds\":[\"10001\"]}");
        when(jira.project(anyString(), anyString(), any(), anyString(), anyString(), eq("10003")))
                .thenThrow(new JiraException(HttpStatus.FORBIDDEN, "JIRA_ACCESS_DENIED", "Not permitted."));
        mvc.perform(put(path() + "/selection").with(jwt().jwt(t -> t.subject(owner.getSupabaseUserId())))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"jiraProjectIds\":[\"10002\",\"10003\"]}"))
                .andExpect(status().isForbidden());
        assertEquals(1, projects.findAllByJiraConnectionIdOrderByNameAscIdAsc(connection.getId()).size());
        assertTrue(saved("10001").isSyncEnabled());
        for (String body : new String[]{"{}", "{\"jiraProjectIds\":[\"10001\",\"10001\"]}", "{\"jiraProjectIds\":[\"SALES\"]}",
                "{\"jiraProjectIds\":[\"10001 OR project=2\"]}", "{\"jiraProjectIds\":[\"\"]}"}) {
            mvc.perform(put(path() + "/selection").with(jwt().jwt(t -> t.subject(owner.getSupabaseUserId())))
                    .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest());
        }
    }

    @Test
    void syncFetchesEveryPageAndIssueTypeAndUpdatesWithoutDuplicates() throws Exception {
        stubAccess();
        select("{\"jiraProjectIds\":[\"10001\"]}");
        var epic = remoteIssue("10001", "20001", "Epic", null, "Ordering");
        var story = remoteIssue("10001", "20002", "Story", "20001", "Place an order");
        var task = remoteIssue("10001", "20003", "Task", "20001", "Configure payment");
        var bug = remoteIssue("10001", "20004", "Bug", null, "Duplicate order");
        var subtask = remoteIssue("10001", "20005", "Subtask", "20002", "Build UI");
        when(jira.issues(anyString(), anyString(), any(), anyString(), anyString(), eq("10001"), nullable(String.class)))
                .thenAnswer(invocation -> invocation.getArgument(6) == null
                        ? new JiraClient.IssueSearchPage(false, "next", List.of(epic, story))
                        : new JiraClient.IssueSearchPage(true, null, List.of(task, bug, subtask)));
        mvc.perform(post(path() + "/sync").with(jwt().jwt(t -> t.subject(owner.getSupabaseUserId()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.projects[0].created").value(5)).andExpect(jsonPath("$.projects[0].fetched").value(5));
        String localId = saved("10001").getId();
        assertEquals(5, issues.countByJiraProjectId(localId));
        assertNotNull(saved("10001").getLastSyncedAt());
        var cached = issues.findAllByJiraProjectId(localId);
        assertTrue(cached.stream().anyMatch(issue -> "20002".equals(issue.getParentJiraIssueId())));
        assertTrue(cached.stream().allMatch(issue -> issue.getDescriptionText().contains("stock")));
        mvc.perform(post(path() + "/sync").with(jwt().jwt(t -> t.subject(owner.getSupabaseUserId()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.projects[0].created").value(0))
                .andExpect(jsonPath("$.projects[0].updated").value(0));
        var edited = remoteIssue("10001", "20002", "Story", "20001", "Place an order - updated");
        stubPage("10001", null, new JiraClient.IssueSearchPage(true, null, List.of(edited)));
        mvc.perform(post(path() + "/sync").with(jwt().jwt(t -> t.subject(owner.getSupabaseUserId()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.projects[0].updated").value(1));
        assertEquals(5, issues.countByJiraProjectId(localId)); // An incomplete remote view never deletes retained issues.
        mvc.perform(get(path() + "/" + localId + "/issues?size=2&page=0")
                        .with(jwt().jwt(t -> t.subject(owner.getSupabaseUserId()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(5))
                .andExpect(jsonPath("$.content", hasSize(2))).andExpect(jsonPath("$.content[0].sourcePayload").doesNotExist());
    }

    @Test
    void laterPageFailurePreservesCacheAndDoesNotAdvanceLastSuccessfulSync() throws Exception {
        stubAccess();
        select("{\"jiraProjectIds\":[\"10001\"]}");
        stubPage("10001", null, new JiraClient.IssueSearchPage(true, null, List.of(remoteIssue("10001", "20001", "Story", null, "Original"))));
        mvc.perform(post(path() + "/sync").with(jwt().jwt(t -> t.subject(owner.getSupabaseUserId())))).andExpect(status().isOk());
        var successAt = saved("10001").getLastSyncedAt();
        when(jira.issues(anyString(), anyString(), any(), anyString(), anyString(), eq("10001"), nullable(String.class)))
                .thenAnswer(invocation -> {
                    if (invocation.getArgument(6) == null) return new JiraClient.IssueSearchPage(false, "next",
                            List.of(remoteIssue("10001", "20001", "Story", null, "Should not be saved")));
                    throw new JiraException(HttpStatus.TOO_MANY_REQUESTS, "JIRA_RATE_LIMITED", "Try later.");
                });
        mvc.perform(post(path() + "/sync").with(jwt().jwt(t -> t.subject(owner.getSupabaseUserId()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.projects[0].errorCode").value("JIRA_RATE_LIMITED"));
        assertEquals("Original", issues.findAllByJiraProjectId(saved("10001").getId()).getFirst().getSummary());
        assertEquals(successAt, saved("10001").getLastSyncedAt());
        assertEquals(JiraSyncStatus.FAILED, saved("10001").getSyncStatus());
    }

    @Test
    void oneSpaceFailureStillAllowsAnotherSpaceToSucceed() throws Exception {
        stubAccess();
        select("{\"jiraProjectIds\":[\"10001\",\"10002\"]}");
        when(jira.issues(anyString(), anyString(), any(), anyString(), anyString(), eq("10001"), nullable(String.class)))
                .thenThrow(new JiraException(HttpStatus.FORBIDDEN, "JIRA_ACCESS_DENIED", "No issue access."));
        stubPage("10002", null, new JiraClient.IssueSearchPage(true, null, List.of(remoteIssue("10002", "30001", "Task", null, "HR task"))));
        mvc.perform(post(path() + "/sync").with(jwt().jwt(t -> t.subject(owner.getSupabaseUserId()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PARTIAL_FAILURE"))
                .andExpect(jsonPath("$.projects[0].status").value("FAILED"))
                .andExpect(jsonPath("$.projects[1].status").value("SUCCEEDED"));
        assertEquals(1, issues.countByJiraProjectId(saved("10002").getId()));
    }

    @Test
    void repeatedCursorOrIssueFromAnotherSpaceFailsBeforeWriting() throws Exception {
        stubAccess();
        select("{\"jiraProjectIds\":[\"10001\"]}");
        stubPage("10001", null, new JiraClient.IssueSearchPage(true, null, List.of(remoteIssue("10002", "30001", "Task", null, "Wrong project"))));
        mvc.perform(post(path() + "/sync").with(jwt().jwt(t -> t.subject(owner.getSupabaseUserId()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.projects[0].errorCode").value("JIRA_INVALID_RESPONSE"));
        when(jira.issues(anyString(), anyString(), any(), anyString(), anyString(), eq("10001"), nullable(String.class)))
                .thenReturn(new JiraClient.IssueSearchPage(false, "same-cursor", List.of()));
        mvc.perform(post(path() + "/sync").with(jwt().jwt(t -> t.subject(owner.getSupabaseUserId()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.projects[0].errorCode").value("JIRA_INVALID_RESPONSE"));
        assertEquals(0, issues.countByJiraProjectId(saved("10001").getId()));
    }

    @Test
    void membersOnlyReadAndCannotAccessOtherWorkspacesCachedIssues() throws Exception {
        stubAccess();
        select("{\"jiraProjectIds\":[\"10001\"]}");
        members.saveAndFlush(WorkspaceMember.builder().workspace(workspace).user(other).role(WorkspaceRole.MEMBER).build());
        mvc.perform(get(path()).with(jwt().jwt(t -> t.subject(other.getSupabaseUserId())))).andExpect(status().isOk());
        mvc.perform(get(path() + "/" + saved("10001").getId() + "/issues").with(jwt().jwt(t -> t.subject(other.getSupabaseUserId()))))
                .andExpect(status().isOk());
        mvc.perform(post(path() + "/sync").with(jwt().jwt(t -> t.subject(other.getSupabaseUserId())))).andExpect(status().isForbidden());
        mvc.perform(put(path() + "/selection").with(jwt().jwt(t -> t.subject(other.getSupabaseUserId())))
                .contentType(MediaType.APPLICATION_JSON).content("{\"jiraProjectIds\":[]}")).andExpect(status().isForbidden());
        Workspace second = workspaces.saveAndFlush(Workspace.builder().name("Other").createdBy(other).build());
        members.saveAndFlush(WorkspaceMember.builder().workspace(second).user(other).role(WorkspaceRole.OWNER).build());
        mvc.perform(get("/api/workspaces/" + second.getId() + "/jira-projects/" + saved("10001").getId() + "/issues")
                .with(jwt().jwt(t -> t.subject(other.getSupabaseUserId())))).andExpect(status().isNotFound());
        User outsider = user();
        mvc.perform(get(path()).with(jwt().jwt(t -> t.subject(outsider.getSupabaseUserId())))).andExpect(status().isNotFound());
        mvc.perform(post(path() + "/sync").with(jwt().jwt(t -> t.subject(outsider.getSupabaseUserId())))).andExpect(status().isNotFound());
    }

    @Test
    void emptySelectionAndDisconnectedConnectionCannotSyncButCachedDataRemainsReadable() throws Exception {
        mvc.perform(post(path() + "/sync").with(jwt().jwt(t -> t.subject(owner.getSupabaseUserId()))))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("JIRA_NO_PROJECTS_SELECTED"));
        stubAccess();
        select("{\"jiraProjectIds\":[\"10001\"]}");
        connection.setStatus(ConnectionStatus.DISCONNECTED);
        connection.setEncryptedApiToken(null);
        connections.saveAndFlush(connection);
        mvc.perform(post(path() + "/sync").with(jwt().jwt(t -> t.subject(owner.getSupabaseUserId()))))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("JIRA_NOT_CONNECTED"));
        mvc.perform(get(path()).with(jwt().jwt(t -> t.subject(owner.getSupabaseUserId()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)));
        select("{\"jiraProjectIds\":[]}");
    }

    @Test
    void pausedSpaceIsNotFetchedAndSelectionMayBeIndependentAcrossWorkspacesOnSameSite() throws Exception {
        stubAccess();
        select("{\"jiraProjectIds\":[\"10001\",\"10002\"]}");
        select("{\"jiraProjectIds\":[\"10001\"]}");
        stubPage("10001", null, new JiraClient.IssueSearchPage(true, null, List.of()));
        mvc.perform(post(path() + "/sync").with(jwt().jwt(t -> t.subject(owner.getSupabaseUserId()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.projects", hasSize(1)));
        verify(jira, never()).issues(anyString(), anyString(), any(), anyString(), anyString(), eq("10002"), any());
        Workspace second = workspaces.saveAndFlush(Workspace.builder().name("Second workspace").createdBy(owner).build());
        members.saveAndFlush(WorkspaceMember.builder().workspace(second).user(owner).role(WorkspaceRole.OWNER).build());
        connections.saveAndFlush(JiraConnection.builder().workspace(second).connectedBy(owner).siteUrl(connection.getSiteUrl())
                .cloudId(connection.getCloudId()).jiraEmail("jira@example.com").tokenType(JiraTokenType.UNSCOPED)
                .encryptedApiToken(cipher.encrypt("secret-token", second.getId())).status(ConnectionStatus.CONNECTED).build());
        mvc.perform(put("/api/workspaces/" + second.getId() + "/jira-projects/selection")
                .with(jwt().jwt(t -> t.subject(owner.getSupabaseUserId()))).contentType(MediaType.APPLICATION_JSON)
                .content("{\"jiraProjectIds\":[\"10001\"]}")).andExpect(status().isOk());
        assertEquals(3, projects.count());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void tokenFailureCommitsReauthStateWithoutCommittingAnInvalidSelection() throws Exception {
        try {
            when(jira.verify(anyString(), anyString(), any(), anyString(), anyString()))
                    .thenThrow(new JiraException(HttpStatus.UNPROCESSABLE_ENTITY, "JIRA_AUTH_FAILED", "Expired token."));
            mvc.perform(put(path() + "/selection").with(jwt().jwt(t -> t.subject(owner.getSupabaseUserId())))
                    .contentType(MediaType.APPLICATION_JSON).content("{\"jiraProjectIds\":[\"10001\"]}"))
                    .andExpect(status().isUnprocessableEntity());
            assertEquals(ConnectionStatus.REAUTH_REQUIRED, connections.findById(connection.getId()).orElseThrow().getStatus());
            assertTrue(projects.findAllByJiraConnectionIdOrderByNameAscIdAsc(connection.getId()).isEmpty());
        } finally {
            connections.deleteById(connection.getId());
            members.findByWorkspaceIdAndUserId(workspace.getId(), owner.getId()).ifPresent(members::delete);
            workspaces.deleteById(workspace.getId());
            users.deleteById(owner.getId()); users.deleteById(other.getId());
        }
    }
}
