package com.workspaceba.repository;

import com.workspaceba.entity.FindingSource;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface FindingSourceRepository extends JpaRepository<FindingSource, String> {
}
