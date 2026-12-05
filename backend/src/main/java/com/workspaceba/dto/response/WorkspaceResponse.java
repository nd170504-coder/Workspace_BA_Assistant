package com.workspaceba.dto.response;

import com.workspaceba.entity.WorkspaceMember;
import com.workspaceba.entity.enums.WorkspaceRole;
import java.time.Instant;

public record WorkspaceResponse(
        String id, String name, String description, String createdBy,
        WorkspaceRole role, Instant createdAt, Instant updatedAt) {
    public static WorkspaceResponse from(WorkspaceMember member) {
        var workspace = member.getWorkspace();
        return new WorkspaceResponse(workspace.getId(), workspace.getName(), workspace.getDescription(),
                workspace.getCreatedBy().getId(), member.getRole(), workspace.getCreatedAt(), workspace.getUpdatedAt());
    }
}
