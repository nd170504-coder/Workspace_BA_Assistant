package com.workspaceba.dto.response;

import com.workspaceba.entity.JiraConnection;
import com.workspaceba.entity.enums.ConnectionStatus;
import com.workspaceba.entity.enums.JiraTokenType;
import java.time.Instant;

public record JiraConnectionResponse(
        String id, String workspaceId, String siteUrl, String cloudId,
        ConnectionStatus status, JiraTokenType tokenType, String connectedBy,
        Instant lastVerifiedAt, Instant createdAt, Instant updatedAt) {
    public static JiraConnectionResponse from(JiraConnection connection) {
        return new JiraConnectionResponse(connection.getId(), connection.getWorkspace().getId(),
                connection.getSiteUrl(), connection.getCloudId(), connection.getStatus(), connection.getTokenType(),
                connection.getConnectedBy().getId(), connection.getLastVerifiedAt(),
                connection.getCreatedAt(), connection.getUpdatedAt());
    }

    public static JiraConnectionResponse disconnected(String workspaceId) {
        return new JiraConnectionResponse(null, workspaceId, null, null, ConnectionStatus.DISCONNECTED,
                null, null, null, null, null);
    }
}
