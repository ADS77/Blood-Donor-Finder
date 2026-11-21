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
@Table(name = "organization_stock_history")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class OrganizationStockHistory {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "stock_id", nullable = false)
    private OrganizationBloodStock stock;

    @Enumerated(EnumType.STRING)
    @Column(name = "blood_group", nullable = false)
    private BloodGroup bloodGroup;

    @Enumerated(EnumType.STRING)
    @Column(name = "old_stock_level")
    private StockLevel oldStockLevel;

    @Enumerated(EnumType.STRING)
    @Column(name = "new_stock_level", nullable = false)
    private StockLevel newStockLevel;

    @Column(name = "old_units")
    private Integer oldUnits;

    @Column(name = "new_units")
    private Integer newUnits;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by")
    private User updatedBy;

    @Column(columnDefinition = "TEXT")
    private String notes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public static OrganizationStockHistory of(OrganizationBloodStock stock, StockLevel oldLevel,
                                              Integer oldUnits, User updater, String notes) {
        OrganizationStockHistory history = new OrganizationStockHistory();
        history.setStock(stock);
        history.setBloodGroup(stock.getBloodGroup());
        history.setOldStockLevel(oldLevel);
        history.setNewStockLevel(stock.getStockLevel());
        history.setOldUnits(oldUnits);
        history.setNewUnits(stock.getUnitsAvailable());
        history.setUpdatedBy(updater);
        history.setNotes(notes);
        return history;
    }
}
