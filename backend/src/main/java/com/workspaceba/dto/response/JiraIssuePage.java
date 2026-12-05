package com.workspaceba.dto.response;

import java.util.List;

public record JiraIssuePage(int page, int size, long totalElements, int totalPages, boolean last, List<JiraIssueResponse> content) {
}
