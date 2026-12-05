package com.workspaceba.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UpdateWorkspaceRequest(
        @Schema(example = "BA Team - Updated", description = "Omitted or null keeps the current name.")
        @Pattern(regexp = "(?s).*\\S.*", message = "must not be blank") @Size(max = 150) String name,
        @Schema(example = "Updated description", description = "Omitted or null keeps the current description. Empty string clears it.")
        @Size(max = 10000) String description) {
    public UpdateWorkspaceRequest {
        name = name == null ? null : name.strip();
        description = description == null ? null : description.strip();
    }
}
