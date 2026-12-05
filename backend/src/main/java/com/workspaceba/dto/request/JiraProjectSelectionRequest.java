package com.workspaceba.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import java.util.List;

public record JiraProjectSelectionRequest(
        @NotNull @Size(max = 20)
        @Schema(description = "Full replacement of selected Jira project IDs from the live Spaces endpoint. Empty list pauses all. These are upstream Jira IDs, not keys or local database IDs.", example = "[\"10001\", \"10002\"]")
        List<@NotBlank @Pattern(regexp = "[0-9]{1,30}") String> jiraProjectIds) {
}
