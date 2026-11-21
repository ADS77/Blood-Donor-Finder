package com.bd.blooddonorfinder.modules.donation.domain.model;

import com.bd.blooddonorfinder.modules.request.domain.model.BloodRequest;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "dispute_clarification")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class DisputeClarification {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "request_id", nullable = false)
    private BloodRequest request;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "author_id", nullable = false)
    private User author;

    @Enumerated(EnumType.STRING)
    @Column(name = "author_role", nullable = false, length = 20)
    private DisputeClarificationRole authorRole;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String message;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private List<String> attachments;

    @Column(name = "is_visible_to_other_party", nullable = false)
    private Boolean isVisibleToOtherParty = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public static DisputeClarification of(BloodRequest request, User author,
                                         DisputeClarificationRole role, String message) {
        DisputeClarification clarification = new DisputeClarification();
        clarification.setRequest(request);
        clarification.setAuthor(author);
        clarification.setAuthorRole(role);
        clarification.setMessage(message);
        return clarification;
    }
}
