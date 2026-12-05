package com.workspaceba.entity;

import com.workspaceba.entity.enums.ConnectionStatus;
import com.workspaceba.entity.enums.JiraTokenType;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;

@Entity
@Table(name = "jira_connection", schema = "app",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_connection_workspace_cloud", columnNames = {"workspace_id", "cloud_id"}),
                @UniqueConstraint(name = "uk_connection_workspace", columnNames = "workspace_id")},
        indexes = @Index(name = "idx_connection_connected_by", columnList = "connected_by"))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class JiraConnection {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(nullable = false, updatable = false)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "workspace_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_connection_workspace"))
    private Workspace workspace;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "connected_by", nullable = false,
            foreignKey = @ForeignKey(name = "fk_connection_connected_by"))
    private User connectedBy;

    @Column(name = "site_url", nullable = false, columnDefinition = "text")
    private String siteUrl;

    @Column(name = "cloud_id", nullable = false, length = 255)
    private String cloudId;

    @Column(name = "jira_email", length = 255)
    private String jiraEmail;

    @Column(name = "jira_account_id", length = 255)
    private String jiraAccountId;

    @JsonIgnore
    @Column(name = "encrypted_api_token", columnDefinition = "text")
    private String encryptedApiToken;

    @Enumerated(EnumType.STRING)
    @Column(name = "token_type", length = 20)
    private JiraTokenType tokenType;

    @Column(name = "last_verified_at")
    private Instant lastVerifiedAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    @Builder.Default
    private ConnectionStatus status = ConnectionStatus.DISCONNECTED;

    @Column(name = "last_synced_at")
    private Instant lastSyncedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
