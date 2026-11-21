package com.bd.blooddonorfinder.modules.trust.domain.repository;

import com.bd.blooddonorfinder.modules.trust.domain.model.Organization;
import com.bd.blooddonorfinder.modules.trust.domain.model.OrganizationType;
import com.bd.blooddonorfinder.modules.trust.domain.model.VerificationStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Repository
public interface OrganizationRepository extends JpaRepository<Organization, UUID> {

    List<Organization> findByType(OrganizationType type);

    List<Organization> findByVerificationStatus(VerificationStatus status);

    List<Organization> findByIsActiveAndVerificationStatus(Boolean isActive, VerificationStatus status);

    @Query(value = """
        SELECT * FROM organization
        WHERE earth_box(ll_to_earth(:lat, :lon), :radius) @> ll_to_earth(latitude, longitude)
        AND is_active = true
        AND verification_status = 'VERIFIED'
        ORDER BY earth_distance(ll_to_earth(:lat, :lon), ll_to_earth(latitude, longitude))
        LIMIT :limit
        """, nativeQuery = true)
    List<Organization> findNearbyOrganizations(@Param("lat") BigDecimal latitude,
                                              @Param("lon") BigDecimal longitude,
                                              @Param("radius") double radius,
                                              @Param("limit") int limit);

    @Query("SELECT o FROM Organization o WHERE o.isActive = true " +
           "AND o.verificationStatus = 'VERIFIED' " +
           "AND LOWER(o.name) LIKE LOWER(CONCAT('%', :query, '%'))")
    List<Organization> searchByName(@Param("query") String query);
}
