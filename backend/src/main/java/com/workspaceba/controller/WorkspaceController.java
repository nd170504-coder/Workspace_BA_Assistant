package com.workspaceba.controller;

import com.workspaceba.dto.request.CreateWorkspaceRequest;
import com.workspaceba.dto.request.UpdateWorkspaceRequest;
import com.workspaceba.dto.response.WorkspaceResponse;
import com.workspaceba.service.WorkspaceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import java.net.URI;
import java.util.List;

@Tag(name = "Workspaces", description = "Workspace access is scoped to the authenticated user's membership. Requires an active profile.")
@RestController
@RequestMapping("/api/workspaces")
@RequiredArgsConstructor
public class WorkspaceController {
    private final WorkspaceService workspaceService;

    @Operation(summary = "Create a workspace", description = "Creates the workspace and its OWNER membership atomically. Owner is derived from the bearer token.")
    @ApiResponse(responseCode = "201", description = "Workspace created; Location contains its URL.")
    @PostMapping
    public ResponseEntity<WorkspaceResponse> create(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt,
                                                   @Valid @RequestBody CreateWorkspaceRequest request) {
        WorkspaceResponse response = workspaceService.create(jwt, request);
        return ResponseEntity.created(URI.create("/api/workspaces/" + response.id())).body(response);
    }

    @Operation(summary = "List my workspaces", description = "Returns only joined workspaces, newest first. role is the current user's workspace role.")
    @GetMapping
    public List<WorkspaceResponse> list(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt) {
        return workspaceService.list(jwt);
    }

    @Operation(summary = "Get workspace details")
    @ApiResponse(responseCode = "404", description = "Workspace does not exist or you are not a member.")
    @GetMapping("/{id}")
    public WorkspaceResponse get(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
        return workspaceService.get(jwt, id);
    }

    @Operation(summary = "Update a workspace", description = "OWNER and ADMIN only. Send at least one non-null field. Empty description clears it; omitted/null fields stay unchanged.")
    @ApiResponse(responseCode = "403", description = "Account suspended or membership role cannot update this workspace.")
    @ApiResponse(responseCode = "404", description = "Workspace does not exist or you are not a member.")
    @PatchMapping("/{id}")
    public WorkspaceResponse update(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt, @PathVariable String id,
                                    @Valid @RequestBody UpdateWorkspaceRequest request) {
        return workspaceService.update(jwt, id, request);
    }
}
