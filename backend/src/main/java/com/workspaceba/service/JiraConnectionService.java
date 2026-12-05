package com.workspaceba.service;

import com.workspaceba.dto.request.JiraConnectRequest;
import com.workspaceba.dto.response.JiraConnectionResponse;
import com.workspaceba.dto.response.JiraSpacePage;
import com.workspaceba.entity.JiraConnection;
import com.workspaceba.entity.WorkspaceMember;
import com.workspaceba.entity.enums.ConnectionStatus;
import com.workspaceba.entity.enums.UserStatus;
import com.workspaceba.entity.enums.WorkspaceRole;
import com.workspaceba.exception.JiraException;
import com.workspaceba.integration.jira.JiraClient;
import com.workspaceba.integration.jira.JiraSiteUrl;
import com.workspaceba.integration.jira.JiraTokenCipher;
import com.workspaceba.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.time.Instant;
import java.util.Locale;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class JiraConnectionService {
    private final UserRepository users;
    private final WorkspaceMemberRepository members;
    private final WorkspaceRepository workspaces;
    private final JiraConnectionRepository connections;
    private final JiraClient jira;
    private final JiraTokenCipher cipher;

    @Transactional
    public JiraConnectionResponse connect(Jwt jwt, String workspaceId, JiraConnectRequest request) {
        WorkspaceMember member = requireMember(jwt, workspaceId);
        requireManager(member);
        lockWorkspace(workspaceId);
        String siteUrl = JiraSiteUrl.normalize(request.siteUrl());
        cipher.requireConfigured();
        JiraConnection connection = connections.findByWorkspaceId(workspaceId).orElse(null);
        if (connection != null && !connection.getSiteUrl().equals(siteUrl)) {
            throw new JiraException(HttpStatus.CONFLICT, "JIRA_SITE_CONFLICT",
                    "This workspace is already linked to another Jira site. Reconnect the original site or use another workspace.");
        }
        String email = request.email().toLowerCase(Locale.ROOT);
        String cloudId = jira.cloudId(siteUrl);
        String accountId = jira.verify(siteUrl, cloudId, request.tokenType(), email, request.apiToken());
        // Failed verification never overwrites an existing working connection.
        if (connection == null) connection = JiraConnection.builder().workspace(member.getWorkspace()).build();
        if (connection.getCloudId() != null && !connection.getCloudId().equals(cloudId)) {
            throw new JiraException(HttpStatus.CONFLICT, "JIRA_SITE_CONFLICT", "The Jira site's cloud ID has changed. Use another workspace.");
        }
        connection.setSiteUrl(siteUrl);
        connection.setCloudId(cloudId);
        connection.setJiraEmail(email);
        connection.setJiraAccountId(accountId);
        connection.setTokenType(request.tokenType());
        connection.setEncryptedApiToken(cipher.encrypt(request.apiToken(), workspaceId));
        connection.setConnectedBy(member.getUser());
        connection.setStatus(ConnectionStatus.CONNECTED);
        connection.setLastVerifiedAt(Instant.now());
        return JiraConnectionResponse.from(connections.saveAndFlush(connection));
    }

    public JiraConnectionResponse status(Jwt jwt, String workspaceId) {
        requireMember(jwt, workspaceId);
        return connections.findByWorkspaceId(workspaceId).map(JiraConnectionResponse::from)
                .orElseGet(() -> JiraConnectionResponse.disconnected(workspaceId));
    }

    @Transactional
    public void disconnect(Jwt jwt, String workspaceId) {
        requireManager(requireMember(jwt, workspaceId));
        lockWorkspace(workspaceId);
        connections.findByWorkspaceId(workspaceId).ifPresent(connection -> {
            connection.setEncryptedApiToken(null);
            connection.setJiraEmail(null);
            connection.setJiraAccountId(null);
            connection.setStatus(ConnectionStatus.DISCONNECTED);
            connections.saveAndFlush(connection);
        });
    }

    @Transactional(noRollbackFor = JiraException.class)
    public JiraSpacePage spaces(Jwt jwt, String workspaceId, int startAt, int maxResults) {
        requireMember(jwt, workspaceId);
        lockWorkspace(workspaceId);
        JiraConnection connection = connections.findByWorkspaceId(workspaceId).orElseThrow(() -> notConnected());
        if (connection.getStatus() != ConnectionStatus.CONNECTED || connection.getEncryptedApiToken() == null
                || connection.getJiraEmail() == null) throw notConnected();
        String token = cipher.decrypt(connection.getEncryptedApiToken(), workspaceId);
        try {
            // Some project APIs permit anonymous reads. Verify identity first so revoked tokens cannot appear healthy.
            jira.verify(connection.getSiteUrl(), connection.getCloudId(), connection.getTokenType(), connection.getJiraEmail(), token);
            JiraSpacePage page = jira.spaces(connection.getSiteUrl(), connection.getCloudId(), connection.getTokenType(),
                    connection.getJiraEmail(), token, startAt, maxResults);
            connection.setLastVerifiedAt(Instant.now());
            connections.saveAndFlush(connection);
            return page;
        } catch (JiraException exception) {
            if ("JIRA_AUTH_FAILED".equals(exception.getCode()) || "JIRA_ACCOUNT_INACTIVE".equals(exception.getCode())) {
                connection.setStatus(ConnectionStatus.REAUTH_REQUIRED);
                connection.setEncryptedApiToken(null);
                connections.saveAndFlush(connection);
            }
            throw exception;
        }
    }

    WorkspaceMember requireMember(Jwt jwt, String workspaceId) {
        var user = users.findBySupabaseUserId(jwt.getSubject()).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Profile not found. Call POST /api/users/me/sync first."));
        if (user.getStatus() != UserStatus.ACTIVE) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Account is suspended.");
        return members.findByWorkspaceIdAndUserId(workspaceId, user.getId()).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Workspace not found."));
    }

    void lockWorkspace(String workspaceId) {
        workspaces.findByIdForUpdate(workspaceId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Workspace not found."));
    }

    static void requireManager(WorkspaceMember member) {
        if (member.getRole() != WorkspaceRole.OWNER && member.getRole() != WorkspaceRole.ADMIN) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only OWNER or ADMIN can manage the Jira connection.");
        }
    }

    JiraConnection requireConnected(String workspaceId) {
        JiraConnection connection = connections.findByWorkspaceId(workspaceId).orElseThrow(JiraConnectionService::notConnected);
        if (connection.getStatus() != ConnectionStatus.CONNECTED || connection.getEncryptedApiToken() == null
                || connection.getJiraEmail() == null) throw notConnected();
        return connection;
    }

    @Transactional(noRollbackFor = JiraException.class)
    String verifiedToken(JiraConnection connection) {
        String token = cipher.decrypt(connection.getEncryptedApiToken(), connection.getWorkspace().getId());
        try {
            jira.verify(connection.getSiteUrl(), connection.getCloudId(), connection.getTokenType(), connection.getJiraEmail(), token);
            connection.setLastVerifiedAt(Instant.now());
            connections.saveAndFlush(connection);
            return token;
        } catch (JiraException exception) {
            markAuthenticationFailure(connection, exception);
            throw exception;
        }
    }

    void markAuthenticationFailure(JiraConnection connection, JiraException exception) {
        if ("JIRA_AUTH_FAILED".equals(exception.getCode()) || "JIRA_ACCOUNT_INACTIVE".equals(exception.getCode())) {
            connection.setStatus(ConnectionStatus.REAUTH_REQUIRED);
            connection.setEncryptedApiToken(null);
            connections.saveAndFlush(connection);
        }
    }

    private static JiraException notConnected() {
        return new JiraException(HttpStatus.CONFLICT, "JIRA_NOT_CONNECTED", "Connect or reconnect Jira before listing spaces.");
    }
}
