package com.workspaceba.repository;

import com.workspaceba.entity.JiraIssue;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import java.util.List;

@Repository
public interface JiraIssueRepository extends JpaRepository<JiraIssue, String> {
    List<JiraIssue> findAllByJiraProjectId(String projectId);
    long countByJiraProjectId(String projectId);
    Page<JiraIssue> findByJiraProjectId(String projectId, Pageable pageable);
}
