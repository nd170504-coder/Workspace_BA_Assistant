package com.workspaceba.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Map;
import java.util.LinkedHashMap;

@Entity
@Table(name = "jira_issue", schema = "app",
        uniqueConstraints = @UniqueConstraint(name = "uk_issue_project_jira",
                columnNames = {"jira_project_id", "jira_issue_id"}),
        indexes = @Index(name = "idx_issue_key", columnList = "issue_key"))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class JiraIssue {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(nullable = false, updatable = false)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "jira_project_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_issue_project"))
    private JiraProject jiraProject;

    @Column(name = "jira_issue_id", nullable = false, length = 100)
    private String jiraIssueId;

    @Column(name = "issue_key", nullable = false, length = 100)
    private String issueKey;

    @Column(name = "parent_jira_issue_id", length = 100)
    private String parentJiraIssueId;

    @Column(nullable = false, columnDefinition = "text")
    private String summary;

    @Column(name = "description_text", columnDefinition = "text")
    private String descriptionText;

    @Column(name = "issue_type", nullable = false, length = 100)
    private String issueType;

    @Column(nullable = false, length = 100)
    private String status;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "source_payload", nullable = false, columnDefinition = "jsonb")
    @Builder.Default
    private Map<String, Object> sourcePayload = new LinkedHashMap<>();

    @Column(name = "jira_created_at", nullable = false)
    private Instant jiraCreatedAt;

    @Column(name = "jira_updated_at", nullable = false)
    private Instant jiraUpdatedAt;

    @UpdateTimestamp
    @Column(name = "synced_at", nullable = false)
    private Instant syncedAt;
}
