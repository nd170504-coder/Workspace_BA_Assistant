package com.workspaceba.controller;

import com.workspaceba.dto.response.*;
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
import org.springframework.http.*;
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
class JiraConnectionControllerTest {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired WorkspaceRepository workspaces;
    @Autowired WorkspaceMemberRepository members;
    @Autowired JiraConnectionRepository connections;
    @Autowired JiraTokenCipher cipher;
    @MockitoBean JiraClient jira;

    private static final String SITE = "https://demo.atlassian.net";
    private static final String CLOUD = "a42d707c-ab93-4456-a6ac-99c5fd841650";
    private static final String BODY = "{\"siteUrl\":\"https://demo.atlassian.net/\",\"email\":\"jira@example.com\",\"apiToken\":\"secret-token\"}";
    private User owner;
    private User other;
    private Workspace workspace;

    @BeforeEach
    void setUp() {
        owner = user();
        other = user();
        workspace = workspaces.saveAndFlush(Workspace.builder().name("Test workspace").createdBy(owner).build());
        join(owner, WorkspaceRole.OWNER);
    }

    private User user() {
        String id = UUID.randomUUID().toString();
        return users.saveAndFlush(User.builder().supabaseUserId(id).email(id + "@example.com").displayName("Tester").build());
    }
    private void join(User user, WorkspaceRole role) {
        members.saveAndFlush(WorkspaceMember.builder().workspace(workspace).user(user).role(role).build());
    }
    private String path() { return "/api/workspaces/" + workspace.getId() + "/jira-connection"; }
    private void stubVerification() {
        when(jira.cloudId(SITE)).thenReturn(CLOUD);
        when(jira.verify(eq(SITE), eq(CLOUD), any(), eq("jira@example.com"), eq("secret-token"))).thenReturn("jira-account");
    }
    private void connect() throws Exception {
        stubVerification();
        mvc.perform(put(path()).with(jwt().jwt(t -> t.subject(owner.getSupabaseUserId())))
                .contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isOk());
    }

    @Test
    void requiresApplicationAuthenticationOnAllEndpoints() throws Exception {
        mvc.perform(get(path())).andExpect(status().isUnauthorized());
        mvc.perform(put(path()).contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isUnauthorized());
        mvc.perform(delete(path())).andExpect(status().isUnauthorized());
        mvc.perform(get(path() + "/spaces")).andExpect(status().isUnauthorized());
        verifyNoInteractions(jira);
    }

    @Test
    void connectsWithEncryptedTokenAndNeverSerializesSecrets() throws Exception {
        stubVerification();
        mvc.perform(put(path()).with(jwt().jwt(t -> t.subject(owner.getSupabaseUserId())))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk()).andExpect(jsonPath("$.siteUrl").value(SITE))
                .andExpect(jsonPath("$.cloudId").value(CLOUD)).andExpect(jsonPath("$.status").value("CONNECTED"))
                .andExpect(jsonPath("$.tokenType").value("UNSCOPED"))
                .andExpect(jsonPath("$.lastVerifiedAt").isNotEmpty())
                .andExpect(jsonPath("$.apiToken").doesNotExist()).andExpect(jsonPath("$.encryptedApiToken").doesNotExist())
                .andExpect(content().string(not(containsString("secret-token"))));
        var stored = connections.findByWorkspaceId(workspace.getId()).orElseThrow();
        assertNotEquals("secret-token", stored.getEncryptedApiToken());
        assertEquals("secret-token", cipher.decrypt(stored.getEncryptedApiToken(), workspace.getId()));
        assertEquals(owner.getId(), stored.getConnectedBy().getId());
    }

    @Test
    void returnsDisconnectedBeforeFirstConnectAndDisconnectErasesCredentials() throws Exception {
        mvc.perform(get(path()).with(jwt().jwt(t -> t.subject(owner.getSupabaseUserId()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("DISCONNECTED"));
        connect();
        for (int i = 0; i < 2; i++) mvc.perform(delete(path()).with(jwt().jwt(t -> t.subject(owner.getSupabaseUserId()))))
                .andExpect(status().isNoContent());
        var connection = connections.findByWorkspaceId(workspace.getId()).orElseThrow();
        assertNull(connection.getEncryptedApiToken());
        assertNull(connection.getJiraEmail());
        assertEquals(ConnectionStatus.DISCONNECTED, connection.getStatus());
        mvc.perform(get(path() + "/spaces").with(jwt().jwt(t -> t.subject(owner.getSupabaseUserId()))))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("JIRA_NOT_CONNECTED"));
    }

    @Test
    void membersCanReadButCannotManageAndOutsidersCannotAccessAnyEndpoint() throws Exception {
        join(other, WorkspaceRole.MEMBER);
        mvc.perform(get(path()).with(jwt().jwt(t -> t.subject(other.getSupabaseUserId())))).andExpect(status().isOk());
        mvc.perform(put(path()).with(jwt().jwt(t -> t.subject(other.getSupabaseUserId())))
                .contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isForbidden());
        mvc.perform(delete(path()).with(jwt().jwt(t -> t.subject(other.getSupabaseUserId())))).andExpect(status().isForbidden());
        User outsider = user();
        mvc.perform(get(path()).with(jwt().jwt(t -> t.subject(outsider.getSupabaseUserId())))).andExpect(status().isNotFound());
        mvc.perform(get(path() + "/spaces").with(jwt().jwt(t -> t.subject(outsider.getSupabaseUserId())))).andExpect(status().isNotFound());
        mvc.perform(put(path()).with(jwt().jwt(t -> t.subject(outsider.getSupabaseUserId())))
                .contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isNotFound());
        mvc.perform(delete(path()).with(jwt().jwt(t -> t.subject(outsider.getSupabaseUserId())))).andExpect(status().isNotFound());
        verifyNoInteractions(jira);
    }

    @Test
    void adminCanConnectAndMemberCanReadPagedSpaces() throws Exception {
        join(other, WorkspaceRole.ADMIN);
        stubVerification();
        mvc.perform(put(path()).with(jwt().jwt(t -> t.subject(other.getSupabaseUserId())))
                .contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isOk());
        join(user(), WorkspaceRole.MEMBER);
        var admin = members.findByWorkspaceIdAndUserId(workspace.getId(), other.getId()).orElseThrow();
        admin.setRole(WorkspaceRole.MEMBER);
        members.saveAndFlush(admin);
        when(jira.spaces(SITE, CLOUD, JiraTokenType.UNSCOPED, "jira@example.com", "secret-token", 10, 5))
                .thenReturn(new JiraSpacePage(10, 5, 11, true,
                        List.of(new JiraSpaceResponse("10001", "BADEMO", "BA Assistant Demo", "software"))));
        mvc.perform(get(path() + "/spaces?startAt=10&maxResults=5")
                        .with(jwt().jwt(t -> t.subject(other.getSupabaseUserId()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.values[0].key").value("BADEMO"))
                .andExpect(jsonPath("$.startAt").value(10));
    }

    @Test
    void failedReconnectPreservesWorkingCredentialsAndDifferentSiteIsRejected() throws Exception {
        connect();
        String originalCipher = connections.findByWorkspaceId(workspace.getId()).orElseThrow().getEncryptedApiToken();
        when(jira.verify(SITE, CLOUD, JiraTokenType.UNSCOPED, "jira@example.com", "wrong-token"))
                .thenThrow(new JiraException(HttpStatus.UNPROCESSABLE_ENTITY, "JIRA_AUTH_FAILED", "Invalid Jira credentials."));
        mvc.perform(put(path()).with(jwt().jwt(t -> t.subject(owner.getSupabaseUserId())))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY.replace("secret-token", "wrong-token")))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("JIRA_AUTH_FAILED"));
        assertEquals(originalCipher, connections.findByWorkspaceId(workspace.getId()).orElseThrow().getEncryptedApiToken());
        mvc.perform(put(path()).with(jwt().jwt(t -> t.subject(owner.getSupabaseUserId())))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY.replace("demo.atlassian.net", "other.atlassian.net")))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("JIRA_SITE_CONFLICT"));
        assertEquals(1, connections.findAll().stream().filter(c -> c.getWorkspace().getId().equals(workspace.getId())).count());
    }

    @Test
    void invalidInputsAndPaginationNeverCallJira() throws Exception {
        for (String body : new String[]{"{}", BODY.replace("jira@example.com", "not-email"),
                BODY.replace("https://demo.atlassian.net/", "http://localhost"), BODY.replace("secret-token", ""),
                BODY.replace("secret-token", "has space")}) {
            mvc.perform(put(path()).with(jwt().jwt(t -> t.subject(owner.getSupabaseUserId())))
                    .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest());
        }
        for (String query : new String[]{"startAt=-1", "maxResults=0", "maxResults=101"}) {
            mvc.perform(get(path() + "/spaces?" + query).with(jwt().jwt(t -> t.subject(owner.getSupabaseUserId()))))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(jira);
    }

    @Test
    void suspendedAccountCannotUseJiraConnection() throws Exception {
        owner.setStatus(UserStatus.SUSPENDED);
        users.saveAndFlush(owner);
        mvc.perform(get(path()).with(jwt().jwt(t -> t.subject(owner.getSupabaseUserId())))).andExpect(status().isForbidden());
        mvc.perform(put(path()).with(jwt().jwt(t -> t.subject(owner.getSupabaseUserId())))
                .contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isForbidden());
        mvc.perform(delete(path()).with(jwt().jwt(t -> t.subject(owner.getSupabaseUserId())))).andExpect(status().isForbidden());
        mvc.perform(get(path() + "/spaces").with(jwt().jwt(t -> t.subject(owner.getSupabaseUserId())))).andExpect(status().isForbidden());
        verifyNoInteractions(jira);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void revokedTokenPersistsReauthStatusAfterFailedRequest() throws Exception {
        try {
            connect();
            when(jira.verify(SITE, CLOUD, JiraTokenType.UNSCOPED, "jira@example.com", "secret-token"))
                    .thenThrow(new JiraException(HttpStatus.UNPROCESSABLE_ENTITY, "JIRA_AUTH_FAILED", "Jira credentials expired."));
            mvc.perform(get(path() + "/spaces").with(jwt().jwt(t -> t.subject(owner.getSupabaseUserId()))))
                    .andExpect(status().isUnprocessableEntity());
            var stored = connections.findByWorkspaceId(workspace.getId()).orElseThrow();
            assertEquals(ConnectionStatus.REAUTH_REQUIRED, stored.getStatus());
            assertNull(stored.getEncryptedApiToken());
            mvc.perform(get(path()).with(jwt().jwt(t -> t.subject(owner.getSupabaseUserId()))))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("REAUTH_REQUIRED"));
        } finally {
            connections.findByWorkspaceId(workspace.getId()).ifPresent(connections::delete);
            members.findByWorkspaceIdAndUserId(workspace.getId(), owner.getId()).ifPresent(members::delete);
            workspaces.deleteById(workspace.getId());
            users.deleteById(owner.getId());
            users.deleteById(other.getId());
        }
    }
}
