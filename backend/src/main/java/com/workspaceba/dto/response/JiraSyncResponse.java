package com.workspaceba.dto.response;

import java.time.Instant;
import java.util.List;

public record JiraSyncResponse(String status, Instant startedAt, Instant completedAt, List<ProjectResult> projects) {
    public record ProjectResult(String projectId, String jiraProjectId, String key, String status,
                                int fetched, int created, int updated, String errorCode, String errorMessage) {}
}
