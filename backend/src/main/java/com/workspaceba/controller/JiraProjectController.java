package com.workspaceba.controller;

import com.workspaceba.dto.request.JiraProjectSelectionRequest;
import com.workspaceba.dto.response.*;
import com.workspaceba.service.JiraProjectService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@Tag(name = "Jira projects", description = "Select Jira Spaces for this Workspace and synchronize their issues. Selection uses upstream Jira IDs; saved project/issue endpoints use local IDs. OWNER/ADMIN write; members read.")
@RestController
@RequestMapping("/api/workspaces/{workspaceId}/jira-projects")
@RequiredArgsConstructor
public class JiraProjectController {
    private final JiraProjectService service;

    @Operation(summary = "Replace selected Jira Spaces", description = "Send the full list of up to 20 numeric Jira project IDs from the live Spaces endpoint. Every selected Space is verified before changes are saved. Empty list pauses all; deselection retains issues and analysis history.")
    @PutMapping("/selection")
    public List<JiraProjectResponse> select(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt,
            @PathVariable String workspaceId, @Valid @RequestBody JiraProjectSelectionRequest request) {
        return service.select(jwt, workspaceId, request);
    }

    @Operation(summary = "List saved Jira Spaces", description = "Includes selected and paused Spaces, cached issue counts and last sync status. Reads local data even when Jira is disconnected.")
    @GetMapping
    public List<JiraProjectResponse> list(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt, @PathVariable String workspaceId) {
        return service.list(jwt, workspaceId);
    }

    @Operation(summary = "Synchronize selected Spaces", description = "Synchronous: wait for completion. Imports all visible issue types and preserves parent IDs. Upserts by upstream issue ID within each saved project. Returns SUCCEEDED, PARTIAL_FAILURE or FAILED with per-Space results; inspect body even on HTTP 200. Remote failure preserves that Space's previous issue cache. Missing/deleted/inaccessible issues are not automatically deleted. Time budget 60s plus an in-flight HTTP call; max 100 pages/10000 issues per Space.")
    @PostMapping("/sync")
    public JiraSyncResponse sync(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt, @PathVariable String workspaceId) {
        return service.syncSelected(jwt, workspaceId);
    }

    @Operation(summary = "List cached issues for a saved Space", description = "projectId is the local UUID from the saved-project list, not a Jira key or numeric Jira project ID. Includes paused Spaces; works offline. Raw upstream payload is not exposed.")
    @GetMapping("/{projectId}/issues")
    public JiraIssuePage issues(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt,
            @PathVariable String workspaceId, @PathVariable String projectId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return service.issues(jwt, workspaceId, projectId, page, size);
    }
}
