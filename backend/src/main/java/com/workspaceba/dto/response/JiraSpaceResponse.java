package com.workspaceba.dto.response;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record JiraSpaceResponse(String id, String key, String name, String projectTypeKey) {
}
