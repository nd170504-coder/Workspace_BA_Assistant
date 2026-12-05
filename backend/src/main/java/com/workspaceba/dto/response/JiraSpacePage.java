package com.workspaceba.dto.response;

import java.util.List;

public record JiraSpacePage(int startAt, int maxResults, int total, boolean isLast, List<JiraSpaceResponse> values) {
}
