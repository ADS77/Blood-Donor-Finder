package com.bd.blooddonorfinder.payload.response;

import com.bd.blooddonorfinder.shared.domain.GeoLocation;
import com.bd.blooddonorfinder.modules.user.domain.model.User;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Public view of one donor, safe to show to any authenticated user.
 *
 * <p>Contact details (email/phone) and exact coordinates are deliberately
 * absent: donors are contacted through chat once a request is accepted, and
 * location precision stays at the neighbourhood level. The last donation date
 * is health-related and left out too. The caller's own full profile is served by {@code GET /api/user/me}.
 *
 * @param totalDonations null when the donor keeps the count private
 * @param badges titles of the earned badges; empty when the donor keeps the count private
 * @param memberSince account creation time, useful as a trust signal
 */
public record DonorDetailDto(
        UUID id,
        String name,
        String bloodGroup,
        Boolean isVerified,
        boolean documentVerified,
        Boolean isAvailable,
        Double rating,
        Long ratingCount,
        Long totalDonations,
        List<String> badges,
        String city,
        String district,
        String country,
        String imageUrl,
        LocalDateTime memberSince
) {

    public static DonorDetailDto from(User user, List<String> badges) {
        GeoLocation geo = user.getGeoLocation();
        String name = user.publicName();
        return new DonorDetailDto(
                user.getId(),
                name.isEmpty() ? "Unknown" : name,
                user.getBloodGroup() != null ? user.getBloodGroup().name() : null,
                user.getIsVerified(),
                user.isDocumentVerified(),
                user.getIsAvailable(),
                user.getRating(),
                user.getRatingCount(),
                user.showsDonationCount() ? user.getTotalDonations() : null,
                user.showsDonationCount() ? badges : List.of(),
                geo != null ? geo.getCity() : null,
                geo != null ? geo.getDistrict() : null,
                geo != null ? geo.getCountry() : null,
                user.showsName() ? user.getImageUrl() : null,
                user.getCreatedAt()
        );
    }
}
