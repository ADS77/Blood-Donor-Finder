package com.bd.blooddonorfinder.modules.geosearch.domain.model;

import com.bd.blooddonorfinder.modules.user.domain.model.User;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "saved_search")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SavedSearch {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false, length = 100)
    private String name;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "search_criteria", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> searchCriteria;

    @Column(name = "result_count")
    private Integer resultCount;

    @Column(name = "last_searched_at")
    private Instant lastSearchedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public void updateSearchResults(Integer count) {
        this.resultCount = count;
        this.lastSearchedAt = Instant.now();
    }
}
