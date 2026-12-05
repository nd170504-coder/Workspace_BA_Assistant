package com.workspaceba.repository;

import com.workspaceba.entity.WorkspaceMember;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.data.jpa.repository.EntityGraph;
import java.util.List;
import java.util.Optional;

@Repository
public interface WorkspaceMemberRepository extends JpaRepository<WorkspaceMember, String> {
    @EntityGraph(attributePaths = {"workspace", "workspace.createdBy"})
    List<WorkspaceMember> findAllByUserIdOrderByWorkspaceCreatedAtDescWorkspaceIdAsc(String userId);

    @EntityGraph(attributePaths = {"workspace", "workspace.createdBy"})
    Optional<WorkspaceMember> findByWorkspaceIdAndUserId(String workspaceId, String userId);
}
