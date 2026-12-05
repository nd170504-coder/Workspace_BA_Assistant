package com.workspaceba.repository;

import com.workspaceba.entity.AnalysisRun;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface AnalysisRunRepository extends JpaRepository<AnalysisRun, String> {
}
