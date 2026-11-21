package com.bd.blooddonorfinder.modules.trust.domain.model;

import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.shared.domain.BloodGroup;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "organization_blood_stock")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class OrganizationBloodStock {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "organization_id", nullable = false)
    private Organization organization;

    @Enumerated(EnumType.STRING)
    @Column(name = "blood_group", nullable = false)
    private BloodGroup bloodGroup;

    @Enumerated(EnumType.STRING)
    @Column(name = "stock_level", nullable = false)
    private StockLevel stockLevel;

    @Column(name = "units_available")
    private Integer unitsAvailable;

    @Column(name = "last_updated_at", nullable = false)
    private Instant lastUpdatedAt = Instant.now();

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by")
    private User updatedBy;

    @Column(columnDefinition = "TEXT")
    private String notes;

    public void updateStock(StockLevel newLevel, Integer units, User updater, String updateNotes) {
        this.stockLevel = newLevel;
        this.unitsAvailable = units;
        this.updatedBy = updater;
        this.notes = updateNotes;
        this.lastUpdatedAt = Instant.now();
    }

    public boolean isAvailable() {
        return stockLevel != StockLevel.OUT_OF_STOCK;
    }
}
