package com.workspaceba.entity;

import com.workspaceba.entity.enums.SourceType;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

@Entity
@Table(name = "finding_source", schema = "app", indexes = {
        @Index(name = "idx_source_finding", columnList = "analysis_finding_id"),
        @Index(name = "idx_source_issue", columnList = "jira_issue_id")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FindingSource {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(nullable = false, updatable = false)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "analysis_finding_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_source_finding"))
    private AnalysisFinding analysisFinding;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "jira_issue_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_source_issue"))
    private JiraIssue jiraIssue;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_type", nullable = false, length = 20)
    private SourceType sourceType;

    @Column(name = "source_reference", columnDefinition = "text")
    private String sourceReference;

    @Column(nullable = false, updatable = false, columnDefinition = "text")
    private String excerpt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
