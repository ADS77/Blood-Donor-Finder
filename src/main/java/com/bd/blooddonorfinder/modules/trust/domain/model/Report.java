package com.bd.blooddonorfinder.modules.trust.domain.model;

import com.bd.blooddonorfinder.modules.user.domain.model.User;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "report")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Report {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reporter_id", nullable = false)
    private User reporter;

    @Enumerated(EnumType.STRING)
    @Column(name = "reported_entity_type", nullable = false)
    private ReportEntityType reportedEntityType;

    @Column(name = "reported_entity_id", nullable = false)
    private UUID reportedEntityId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reported_user_id")
    private User reportedUser;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ReportCategory category;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "report_status")
    private ReportStatus status = ReportStatus.PENDING;

    @Column(nullable = false)
    private Integer priority = 1;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewed_by")
    private User reviewedBy;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "resolution_notes", columnDefinition = "TEXT")
    private String resolutionNotes;

    @Column(name = "action_taken", length = 100)
    private String actionTaken;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }

    /** Whether an admin still has to decide. */
    public boolean isOpen() {
        return reviewedAt == null;
    }

    public void markUnderReview() {
        this.status = ReportStatus.UNDER_REVIEW;
    }

    public void resolve(User admin, String notes, String action) {
        this.status = ReportStatus.RESOLVED;
        this.reviewedBy = admin;
        this.reviewedAt = Instant.now();
        this.resolutionNotes = notes;
        this.actionTaken = action;
    }

    public void dismiss(User admin, String notes) {
        this.status = ReportStatus.DISMISSED;
        this.reviewedBy = admin;
        this.reviewedAt = Instant.now();
        this.resolutionNotes = notes;
    }
}
