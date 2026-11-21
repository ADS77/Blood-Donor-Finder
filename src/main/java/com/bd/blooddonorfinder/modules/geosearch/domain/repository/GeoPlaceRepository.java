package com.bd.blooddonorfinder.modules.geosearch.domain.repository;

import com.bd.blooddonorfinder.modules.geosearch.domain.model.GeoPlace;
import com.bd.blooddonorfinder.modules.geosearch.domain.model.PlaceType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Repository
public interface GeoPlaceRepository extends JpaRepository<GeoPlace, UUID> {

    List<GeoPlace> findByPlaceTypeAndIsVerifiedOrderByPopularityScoreDesc(PlaceType placeType, Boolean isVerified);

    List<GeoPlace> findByDivisionIdAndIsVerified(UUID divisionId, Boolean isVerified);

    @Query(value = """
        SELECT * FROM geo_place
        WHERE earth_box(ll_to_earth(:lat, :lon), :radius) @> ll_to_earth(latitude, longitude)
        AND is_verified = true
        ORDER BY earth_distance(ll_to_earth(:lat, :lon), ll_to_earth(latitude, longitude))
        LIMIT :limit
        """, nativeQuery = true)
    List<GeoPlace> findNearbyPlaces(@Param("lat") BigDecimal latitude,
                                    @Param("lon") BigDecimal longitude,
                                    @Param("radius") Double radiusMeters,
                                    @Param("limit") int limit);

    @Query(value = """
        SELECT * FROM geo_place
        WHERE (name ILIKE %:query% OR name_bn ILIKE %:query%)
        AND is_verified = true
        ORDER BY popularity_score DESC
        LIMIT :limit
        """, nativeQuery = true)
    List<GeoPlace> searchByName(@Param("query") String query, @Param("limit") int limit);

    @Query(value = """
        SELECT * FROM geo_place
        WHERE similarity(name, :query) > 0.3 OR similarity(name_bn, :query) > 0.3
        AND is_verified = true
        ORDER BY GREATEST(similarity(name, :query), similarity(name_bn, :query)) DESC, popularity_score DESC
        LIMIT :limit
        """, nativeQuery = true)
    List<GeoPlace> autocomplete(@Param("query") String query, @Param("limit") int limit);
}
