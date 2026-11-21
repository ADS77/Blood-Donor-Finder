package com.bd.blooddonorfinder.modules.geosearch.domain.repository;

import com.bd.blooddonorfinder.modules.geosearch.domain.model.DivisionLevel;
import com.bd.blooddonorfinder.modules.geosearch.domain.model.GeoDivision;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface GeoDivisionRepository extends JpaRepository<GeoDivision, UUID> {

    Optional<GeoDivision> findByCode(String code);

    List<GeoDivision> findByLevelAndIsActiveOrderByDisplayOrder(DivisionLevel level, Boolean isActive);

    List<GeoDivision> findByParentIdAndIsActiveOrderByDisplayOrder(UUID parentId, Boolean isActive);

    @Query("SELECT d FROM GeoDivision d WHERE d.level = 'DIVISION' AND d.isActive = true ORDER BY d.displayOrder")
    List<GeoDivision> findAllDivisions();

    @Query("SELECT d FROM GeoDivision d WHERE d.parentId = :divisionId AND d.level = 'DISTRICT' AND d.isActive = true ORDER BY d.displayOrder")
    List<GeoDivision> findDistrictsByDivision(UUID divisionId);

    @Query("SELECT COUNT(d) FROM GeoDivision d WHERE d.parentId = :parentId AND d.isActive = true")
    long countChildrenByParent(UUID parentId);
}
