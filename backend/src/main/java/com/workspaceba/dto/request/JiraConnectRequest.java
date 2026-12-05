package com.workspaceba.dto.request;

import com.workspaceba.entity.enums.JiraTokenType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;

public record JiraConnectRequest(
        @NotBlank @Size(max = 255) @Schema(example = "https://your-team.atlassian.net") String siteUrl,
        @NotBlank @Email @Size(max = 255) @Schema(example = "you@example.com") String email,
        @NotBlank @Size(max = 4096) @Pattern(regexp = "[\\x21-\\x7E]+", message = "must contain only printable non-space ASCII characters")
        @Schema(format = "password", accessMode = Schema.AccessMode.WRITE_ONLY, description = "API token from the same Atlassian account as email. Never returned.") String apiToken,
        @Schema(defaultValue = "UNSCOPED", description = "UNSCOPED calls the site directly. SCOPED uses the Atlassian API gateway.") JiraTokenType tokenType) {
    public JiraConnectRequest {
        siteUrl = siteUrl == null ? null : siteUrl.strip();
        email = email == null ? null : email.strip();
        apiToken = apiToken == null ? null : apiToken.strip();
        tokenType = tokenType == null ? JiraTokenType.UNSCOPED : tokenType;
    }

    @Override
    public String toString() { return "JiraConnectRequest[credentials=REDACTED]"; }
}
