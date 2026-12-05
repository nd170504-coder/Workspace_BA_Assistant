package com.workspaceba.repository;

import com.workspaceba.entity.JiraProject;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface JiraProjectRepository extends JpaRepository<JiraProject, String> {
}
