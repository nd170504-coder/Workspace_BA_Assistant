package com.workspaceba.entity;

import jakarta.persistence.*;
import com.workspaceba.entity.enums.JiraSyncStatus;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;

@Entity
@Table(name = "jira_project", schema = "app",
        uniqueConstraints = @UniqueConstraint(name = "uk_project_connection_jira",
                columnNames = {"jira_connection_id", "jira_project_id"}))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class JiraProject {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(nullable = false, updatable = false)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "jira_connection_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_project_connection"))
    private JiraConnection jiraConnection;

    @Column(name = "jira_project_id", nullable = false, length = 100)
    private String jiraProjectId;

    @Column(name = "project_key", nullable = false, length = 100)
    private String projectKey;

    @Column(nullable = false, length = 255)
    private String name;

    @Column(columnDefinition = "text")
    private String description;

    @Column(name = "sync_enabled", nullable = false, columnDefinition = "boolean default true")
    @Builder.Default
    private boolean syncEnabled = true;

    @Enumerated(EnumType.STRING)
    @Column(name = "sync_status", nullable = false, columnDefinition = "varchar(20) default 'NOT_SYNCED'")
    @Builder.Default
    private JiraSyncStatus syncStatus = JiraSyncStatus.NOT_SYNCED;

    @Column(name = "last_sync_attempt_at")
    private Instant lastSyncAttemptAt;

    @Column(name = "last_sync_error", columnDefinition = "text")
    private String lastSyncError;

    @Column(name = "last_synced_at")
    private Instant lastSyncedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
