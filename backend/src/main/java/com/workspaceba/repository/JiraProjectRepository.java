package com.workspaceba.repository;

import com.workspaceba.entity.JiraProject;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;

@Repository
public interface JiraProjectRepository extends JpaRepository<JiraProject, String> {
    List<JiraProject> findAllByJiraConnectionIdOrderByNameAscIdAsc(String connectionId);
    Optional<JiraProject> findByIdAndJiraConnectionWorkspaceId(String id, String workspaceId);
}
