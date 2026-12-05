package com.workspaceba.dto.response;

import com.workspaceba.entity.JiraIssue;
import java.time.Instant;

public record JiraIssueResponse(String id, String projectId, String jiraIssueId, String key,
                                String parentJiraIssueId, String summary, String descriptionText,
                                String issueType, String status, Instant jiraCreatedAt,
                                Instant jiraUpdatedAt, Instant syncedAt) {
    public static JiraIssueResponse from(JiraIssue issue) {
        return new JiraIssueResponse(issue.getId(), issue.getJiraProject().getId(), issue.getJiraIssueId(),
                issue.getIssueKey(), issue.getParentJiraIssueId(), issue.getSummary(), issue.getDescriptionText(),
                issue.getIssueType(), issue.getStatus(), issue.getJiraCreatedAt(), issue.getJiraUpdatedAt(), issue.getSyncedAt());
    }
}
