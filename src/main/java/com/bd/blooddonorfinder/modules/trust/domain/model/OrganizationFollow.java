package com.bd.blooddonorfinder.modules.trust.domain.model;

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
@Table(name = "organization_follow")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class OrganizationFollow {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "organization_id", nullable = false)
    private Organization organization;

    @Column(name = "notify_on_stock_update", nullable = false)
    private Boolean notifyOnStockUpdate = true;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "notify_blood_groups", columnDefinition = "jsonb")
    private List<String> notifyBloodGroups;

    @Column(name = "followed_at", nullable = false, updatable = false)
    private Instant followedAt = Instant.now();

    public static OrganizationFollow of(User user, Organization organization) {
        OrganizationFollow follow = new OrganizationFollow();
        follow.setUser(user);
        follow.setOrganization(organization);
        return follow;
    }
}
