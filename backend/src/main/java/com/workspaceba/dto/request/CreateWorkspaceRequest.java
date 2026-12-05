package com.workspaceba.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateWorkspaceRequest(
        @Schema(example = "BA Team") @NotBlank @Size(max = 150) String name,
        @Schema(example = "Requirement analysis for our product") @Size(max = 10000) String description) {
    public CreateWorkspaceRequest {
        name = name == null ? null : name.strip();
        description = description == null ? null : description.strip();
    }
}
