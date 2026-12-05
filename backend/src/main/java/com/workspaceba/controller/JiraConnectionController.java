package com.workspaceba.controller;

import com.workspaceba.dto.request.JiraConnectRequest;
import com.workspaceba.dto.response.JiraConnectionResponse;
import com.workspaceba.dto.response.JiraSpacePage;
import com.workspaceba.service.JiraConnectionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@Tag(name = "Jira connections", description = "Connect a Jira Cloud site using email + API token for local testing. OWNER/ADMIN manage credentials; members can read status and spaces. Tokens are never returned.")
@RestController
@RequestMapping("/api/workspaces/{workspaceId}/jira-connection")
@RequiredArgsConstructor
public class JiraConnectionController {
    private final JiraConnectionService service;

    @Operation(summary = "Connect or reconnect Jira", description = "Verifies credentials before saving. One site per workspace; reconnect the same site to replace credentials. Site URL must be an HTTPS *.atlassian.net root URL. tokenType defaults to UNSCOPED; choose SCOPED for a token with scopes.")
    @PutMapping
    public JiraConnectionResponse connect(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt,
            @PathVariable String workspaceId, @Valid @RequestBody JiraConnectRequest request) {
        return service.connect(jwt, workspaceId, request);
    }

    @Operation(summary = "Get saved Jira connection status", description = "Returns DISCONNECTED when never connected. Does not call Jira; lastVerifiedAt is the last successful remote check.")
    @GetMapping
    public JiraConnectionResponse status(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt, @PathVariable String workspaceId) {
        return service.status(jwt, workspaceId);
    }

    @Operation(summary = "Disconnect Jira", description = "OWNER/ADMIN only. Erases locally stored credentials; does not revoke the token in Atlassian. Safe to repeat. Keeps site metadata for future reconnects.")
    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void disconnect(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt, @PathVariable String workspaceId) {
        service.disconnect(jwt, workspaceId);
    }

    @Operation(summary = "List available Jira Spaces", description = "Reads a page of Jira projects (now called Spaces) using the connected account. Does not import projects/issues. Invalid credentials mark the connection REAUTH_REQUIRED. Jira credential failures return 422, not the application's 401.")
    @GetMapping("/spaces")
    public JiraSpacePage spaces(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt,
            @PathVariable String workspaceId,
            @RequestParam(defaultValue = "0") @Min(0) int startAt,
            @RequestParam(defaultValue = "50") @Min(1) @Max(100) int maxResults) {
        return service.spaces(jwt, workspaceId, startAt, maxResults);
    }
}
