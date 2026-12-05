package com.workspaceba.service;

import com.workspaceba.dto.request.CreateWorkspaceRequest;
import com.workspaceba.dto.request.UpdateWorkspaceRequest;
import com.workspaceba.dto.response.WorkspaceResponse;
import com.workspaceba.entity.User;
import com.workspaceba.entity.Workspace;
import com.workspaceba.entity.WorkspaceMember;
import com.workspaceba.entity.enums.UserStatus;
import com.workspaceba.entity.enums.WorkspaceRole;
import com.workspaceba.repository.UserRepository;
import com.workspaceba.repository.WorkspaceRepository;
import com.workspaceba.repository.WorkspaceMemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class WorkspaceService {
    private final UserRepository userRepository;
    private final WorkspaceRepository workspaceRepository;
    private final WorkspaceMemberRepository memberRepository;

    @Transactional
    public WorkspaceResponse create(Jwt jwt, CreateWorkspaceRequest request) {
        User user = currentUser(jwt);
        Workspace workspace = workspaceRepository.saveAndFlush(Workspace.builder()
                .name(request.name()).description(normalizeDescription(request.description()))
                .createdBy(user).build());
        WorkspaceMember member = memberRepository.saveAndFlush(WorkspaceMember.builder()
                .workspace(workspace).user(user).role(WorkspaceRole.OWNER).build());
        return WorkspaceResponse.from(member);
    }

    public List<WorkspaceResponse> list(Jwt jwt) {
        User user = currentUser(jwt);
        return memberRepository.findAllByUserIdOrderByWorkspaceCreatedAtDescWorkspaceIdAsc(user.getId())
                .stream().map(WorkspaceResponse::from).toList();
    }

    public WorkspaceResponse get(Jwt jwt, String workspaceId) {
        return WorkspaceResponse.from(requireMember(workspaceId, currentUser(jwt)));
    }

    @Transactional
    public WorkspaceResponse update(Jwt jwt, String workspaceId, UpdateWorkspaceRequest request) {
        WorkspaceMember member = requireMember(workspaceId, currentUser(jwt));
        if (member.getRole() != WorkspaceRole.OWNER && member.getRole() != WorkspaceRole.ADMIN) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only OWNER or ADMIN can update this workspace.");
        }
        if (request.name() == null && request.description() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Provide name or description to update.");
        }
        Workspace workspace = member.getWorkspace();
        if (request.name() != null) workspace.setName(request.name());
        if (request.description() != null) workspace.setDescription(normalizeDescription(request.description()));
        workspaceRepository.saveAndFlush(workspace);
        return WorkspaceResponse.from(member);
    }

    private User currentUser(Jwt jwt) {
        User user = userRepository.findBySupabaseUserId(jwt.getSubject()).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Profile not found. Call POST /api/users/me/sync first."));
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Account is suspended.");
        }
        return user;
    }

    private WorkspaceMember requireMember(String workspaceId, User user) {
        // Same response for an unknown workspace and a non-member: do not disclose its existence.
        return memberRepository.findByWorkspaceIdAndUserId(workspaceId, user.getId()).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Workspace not found."));
    }

    private static String normalizeDescription(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
