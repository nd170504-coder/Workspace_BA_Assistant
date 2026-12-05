package com.workspaceba.repository;

import com.workspaceba.entity.JiraConnection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface JiraConnectionRepository extends JpaRepository<JiraConnection, String> {
}
