package com.workspaceba.repository;

import com.workspaceba.entity.JiraConnection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.Optional;

@Repository
public interface JiraConnectionRepository extends JpaRepository<JiraConnection, String> {
    Optional<JiraConnection> findByWorkspaceId(String workspaceId);
}
