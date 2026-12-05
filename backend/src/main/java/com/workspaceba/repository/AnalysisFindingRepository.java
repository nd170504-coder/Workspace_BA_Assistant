package com.workspaceba.repository;

import com.workspaceba.entity.AnalysisFinding;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface AnalysisFindingRepository extends JpaRepository<AnalysisFinding, String> {
}
