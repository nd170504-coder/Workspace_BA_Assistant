package com.workspaceba.controller;

import com.workspaceba.entity.User;
import com.workspaceba.entity.Workspace;
import com.workspaceba.entity.WorkspaceMember;
import com.workspaceba.entity.enums.UserStatus;
import com.workspaceba.entity.enums.WorkspaceRole;
import com.workspaceba.repository.UserRepository;
import com.workspaceba.repository.WorkspaceRepository;
import com.workspaceba.repository.WorkspaceMemberRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class WorkspaceControllerTest {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired WorkspaceRepository workspaces;
    @Autowired WorkspaceMemberRepository members;

    private User owner;
    private User other;
    private Workspace workspace;

    @BeforeEach
    void setUp() {
        owner = user();
        other = user();
        workspace = workspaces.saveAndFlush(Workspace.builder().name("Private workspace")
                .description("Original description").createdBy(owner).build());
        join(owner, WorkspaceRole.OWNER);
    }

    private User user() {
        String subject = UUID.randomUUID().toString();
        return users.saveAndFlush(User.builder().supabaseUserId(subject)
                .email(subject + "@example.com").displayName("Tester").build());
    }

    private void join(User user, WorkspaceRole role) {
        members.saveAndFlush(WorkspaceMember.builder().user(user).workspace(workspace).role(role).build());
    }

    @Test
    void allEndpointsRequireAuthentication() throws Exception {
        mvc.perform(get("/api/workspaces")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/workspaces/" + workspace.getId())).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/workspaces").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"New\"}")).andExpect(status().isUnauthorized());
        mvc.perform(patch("/api/workspaces/" + workspace.getId()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"New\"}")).andExpect(status().isUnauthorized());
    }

    @Test
    void createsWorkspaceWithOwnerAndReturnsLocation() throws Exception {
        String location = mvc.perform(post("/api/workspaces")
                        .with(jwt().jwt(t -> t.subject(other.getSupabaseUserId())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"  BA Team  \",\"description\":\"  Product analysis  \"}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", startsWith("/api/workspaces/")))
                .andExpect(jsonPath("$.name").value("BA Team"))
                .andExpect(jsonPath("$.description").value("Product analysis"))
                .andExpect(jsonPath("$.createdBy").value(other.getId()))
                .andExpect(jsonPath("$.role").value("OWNER"))
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andExpect(jsonPath("$.updatedAt").isNotEmpty())
                .andReturn().getResponse().getHeader("Location");
        String id = location.substring(location.lastIndexOf('/') + 1);
        assertEquals(WorkspaceRole.OWNER, members.findByWorkspaceIdAndUserId(id, other.getId()).orElseThrow().getRole());
        mvc.perform(get(location).with(jwt().jwt(t -> t.subject(other.getSupabaseUserId()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
    }

    @Test
    void listsOnlyJoinedWorkspacesAndHidesOtherUsersWorkspace() throws Exception {
        mvc.perform(get("/api/workspaces").with(jwt().jwt(t -> t.subject(owner.getSupabaseUserId()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(workspace.getId()));
        mvc.perform(get("/api/workspaces").with(jwt().jwt(t -> t.subject(other.getSupabaseUserId()))))
                .andExpect(status().isOk()).andExpect(content().json("[]"));
        mvc.perform(get("/api/workspaces/" + workspace.getId())
                        .with(jwt().jwt(t -> t.subject(other.getSupabaseUserId()))))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.detail").value("Workspace not found."));
        mvc.perform(get("/api/workspaces/" + UUID.randomUUID())
                        .with(jwt().jwt(t -> t.subject(other.getSupabaseUserId()))))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.detail").value("Workspace not found."));
        mvc.perform(patch("/api/workspaces/" + workspace.getId())
                        .with(jwt().jwt(t -> t.subject(other.getSupabaseUserId())))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Stolen\"}"))
                .andExpect(status().isNotFound());
        assertEquals("Private workspace", workspaces.findById(workspace.getId()).orElseThrow().getName());
    }

    @Test
    void ownerCanPatchOneFieldAndClearDescription() throws Exception {
        mvc.perform(patch("/api/workspaces/" + workspace.getId())
                        .with(jwt().jwt(t -> t.subject(owner.getSupabaseUserId())))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"  Updated  \"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Updated"))
                .andExpect(jsonPath("$.description").value("Original description"));
        mvc.perform(patch("/api/workspaces/" + workspace.getId())
                        .with(jwt().jwt(t -> t.subject(owner.getSupabaseUserId())))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"description\":\"\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Updated"))
                .andExpect(jsonPath("$.description").isEmpty());
        assertNull(workspaces.findById(workspace.getId()).orElseThrow().getDescription());
    }

    @Test
    void adminCanUpdateButMemberCanOnlyReadEvenWithOwnerMetadata() throws Exception {
        join(other, WorkspaceRole.MEMBER);
        mvc.perform(get("/api/workspaces/" + workspace.getId())
                        .with(jwt().jwt(t -> t.subject(other.getSupabaseUserId()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("MEMBER"));
        mvc.perform(patch("/api/workspaces/" + workspace.getId())
                        .with(jwt().jwt(t -> t.subject(other.getSupabaseUserId())
                                .claim("user_metadata", java.util.Map.of("role", "OWNER"))))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Rejected\"}"))
                .andExpect(status().isForbidden());
        var member = members.findByWorkspaceIdAndUserId(workspace.getId(), other.getId()).orElseThrow();
        member.setRole(WorkspaceRole.ADMIN);
        members.saveAndFlush(member);
        mvc.perform(patch("/api/workspaces/" + workspace.getId())
                        .with(jwt().jwt(t -> t.subject(other.getSupabaseUserId())))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Admin update\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.name").value("Admin update"));
    }

    @Test
    void rejectsBlankLongAndEmptyUpdatesWithoutWriting() throws Exception {
        long count = workspaces.count();
        for (String body : new String[]{"{}", "{\"name\":\"   \"}",
                "{\"name\":\"" + "x".repeat(151) + "\"}",
                "{\"name\":\"Valid\",\"description\":\"" + "x".repeat(10001) + "\"}"}) {
            mvc.perform(post("/api/workspaces").with(jwt().jwt(t -> t.subject(owner.getSupabaseUserId())))
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }
        for (String body : new String[]{"{}", "{\"name\":null,\"description\":null}",
                "{\"name\":\"   \"}", "{\"name\":\"" + "x".repeat(151) + "\"}",
                "{\"description\":\"" + "x".repeat(10001) + "\"}"}) {
            mvc.perform(patch("/api/workspaces/" + workspace.getId())
                            .with(jwt().jwt(t -> t.subject(owner.getSupabaseUserId())))
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }
        assertEquals(count, workspaces.count());
        assertEquals("Private workspace", workspaces.findById(workspace.getId()).orElseThrow().getName());
    }

    @Test
    void suspendedUserCannotUseAnyWorkspaceEndpoint() throws Exception {
        owner.setStatus(UserStatus.SUSPENDED);
        users.saveAndFlush(owner);
        mvc.perform(get("/api/workspaces").with(jwt().jwt(t -> t.subject(owner.getSupabaseUserId()))))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/workspaces/" + workspace.getId()).with(jwt().jwt(t -> t.subject(owner.getSupabaseUserId()))))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/workspaces").with(jwt().jwt(t -> t.subject(owner.getSupabaseUserId())))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"New\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/workspaces/" + workspace.getId()).with(jwt().jwt(t -> t.subject(owner.getSupabaseUserId())))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Updated\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void missingProfileRequiresSyncWithoutProvisioning() throws Exception {
        String subject = UUID.randomUUID().toString();
        mvc.perform(post("/api/workspaces").with(jwt().jwt(t -> t.subject(subject)))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"New\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail", containsString("/api/users/me/sync")));
        assertTrue(users.findBySupabaseUserId(subject).isEmpty());
    }
}
