package com.workspaceba.dto.response;

import com.workspaceba.entity.JiraProject;
import com.workspaceba.entity.enums.JiraSyncStatus;
import java.time.Instant;

public record JiraProjectResponse(String id, String jiraProjectId, String key, String name, String description,
                                  boolean syncEnabled, JiraSyncStatus syncStatus, long issueCount,
                                  Instant lastSyncAttemptAt, Instant lastSyncedAt, String lastSyncError) {
    public static JiraProjectResponse from(JiraProject project, long issueCount) {
        return new JiraProjectResponse(project.getId(), project.getJiraProjectId(), project.getProjectKey(),
                project.getName(), project.getDescription(), project.isSyncEnabled(), project.getSyncStatus(), issueCount,
                project.getLastSyncAttemptAt(), project.getLastSyncedAt(), project.getLastSyncError());
    }
}
