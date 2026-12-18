package com.bd.blooddonorfinder.modules.user.domain.model;

import com.bd.blooddonorfinder.modules.auth.domain.model.PiiToken;
import com.bd.blooddonorfinder.modules.user.application.dto.PrivacySettingsDto;
import com.bd.blooddonorfinder.shared.domain.BloodGroup;
import com.bd.blooddonorfinder.shared.domain.GeoLocation;
import com.bd.blooddonorfinder.shared.domain.GeoStatus;
import com.bd.blooddonorfinder.shared.security.Role;
import com.bd.blooddonorfinder.payload.request.RegisterRequest;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Entity
@Table(name = "app_user")
@NoArgsConstructor
@Getter
@Setter
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(name = "first_name", nullable = false, length = 100)
    private String firstName;

    @Column(name = "last_name", nullable = false, length = 100)
    private String lastName;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
            name = "phone_token_id",
            foreignKey = @ForeignKey(name = "fk_app_user_phone_token")
    )
    @JsonIgnore
    private PiiToken phoneToken;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
            name = "email_token_id",
            foreignKey = @ForeignKey(name = "fk_app_user_email_token")
    )
    @JsonIgnore
    private PiiToken emailToken;

    @Column(name = "password", nullable = false)
    @JsonIgnore
    private String password;

    @Column(name = "blood_group")
    @Enumerated(EnumType.STRING)
    private BloodGroup bloodGroup;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "user_roles",
            joinColumns = @JoinColumn(name = "user_id"),
            inverseJoinColumns = @JoinColumn(name = "role_id")
    )
    private Set<Role> roles = new HashSet<>();

    @Column(name = "is_verified")
    private Boolean isVerified;

    /** An admin approved the donor's blood report; {@link #isVerified} only means a confirmed account. */
    @Column(name = "document_verified", nullable = false)
    private boolean documentVerified;

    @Column(name = "is_active", nullable = false)
    private boolean isActive;

    /** Set by an admin. The account still exists, but its owner can't sign in and nobody finds them. */
    @Column(nullable = false)
    @JsonIgnore
    private boolean suspended;

    @Column(name = "failed_otp_attempts", nullable = false)
    @JsonIgnore
    private int failedOtpAttempts;

    @Column(name = "locked_until")
    @JsonIgnore
    private Instant lockedUntil;

    @Column(name = "is_available")
    private Boolean isAvailable;

    @Column(name = "last_donation_date")
    private LocalDateTime lastDonationDate;

    @Column(columnDefinition = "DOUBLE DEFAULT 0.0")
    private Double rating = 0.0;

    @Column(columnDefinition = "BIGINT DEFAULT 0")
    private Long totalDonations = 0L;

    /** Number of ratings received — keeps the running average exact. */
    @Column(name = "rating_count", columnDefinition = "BIGINT DEFAULT 0")
    private Long ratingCount = 0L;

    @Column(name = "image_url")
    private String imageUrl;

    @Embedded
    private GeoLocation geoLocation;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "privacy_settings", columnDefinition = "jsonb")
    private Map<String, Object> privacySettings;

    @JsonFormat(pattern="yyyy-MM-dd'T'HH:mm:ss")
    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @JsonFormat(pattern="yyyy-MM-dd'T'HH:mm:ss")
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @Version
    @Column(name = "version")
    @JsonIgnore
    private Long version;

    @Column(nullable = false)
    @JsonIgnore
    private boolean enabled = true;

    public User(String firstName, String lastName, BloodGroup bloodGroup) {
        this.firstName = firstName;
        this.lastName = lastName;
        this.bloodGroup = bloodGroup;
        this.enabled = true;
    }
    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }


    public static User of(RegisterRequest registerRequest, String encodedPass, PiiToken phoneToken, PiiToken emailToken) {
        User user = new User(
                registerRequest.getFirstName(),
                registerRequest.getLastName(),
                registerRequest.getBloodGroup());
        user.setGeoLocation(registerRequest.getGeoLocation() != null ? registerRequest.getGeoLocation().toGeoLocation() : null);
        user.setPassword(encodedPass);
        user.setPhoneToken(phoneToken);
        user.setEmailToken(emailToken);
        user.setIsAvailable(!Boolean.FALSE.equals(registerRequest.getIsAvailable()));
        user.setVersion(1L);
        // Without device coordinates the town is looked up in the background
        if (user.getGeoLocation() != null) {
            boolean fromDevice = user.getGeoLocation().hasCoordinates();
            user.getGeoLocation().setGeoStatus(fromDevice ? GeoStatus.COMPLETED : GeoStatus.PENDING);
            user.getGeoLocation().setGeoUpdatedAt(fromDevice ? Instant.now() : null);
        }
        return user;
    }


    public synchronized void incrementFailedOtpAttempts() {
        this.failedOtpAttempts++;
    }

    public void resetFailedOtpAttempts() {
        this.failedOtpAttempts = 0;
    }

    public synchronized void lockUntil(Instant until) {
        this.lockedUntil = until;
    }

    public boolean isLocked() {
        return lockedUntil != null && Instant.now().isBefore(lockedUntil);
    }

    /** Off: absent from donor search, alerts and invitations. */
    public boolean canBeFound() {
        return !suspended && allows(PrivacySettingsDto.DISCOVERABLE);
    }

    /** Whether a patient who needs the given group can receive this person's blood. */
    public boolean canDonateTo(BloodGroup needed) {
        return bloodGroup != null && bloodGroup.canDonateTo(needed);
    }

    public boolean showsName() {
        return allows(PrivacySettingsDto.SHOW_NAME);
    }

    public boolean showsDonationCount() {
        return allows(PrivacySettingsDto.SHOW_DONATION_COUNT);
    }

    private boolean allows(String setting) {
        return privacySettings == null || !Boolean.FALSE.equals(privacySettings.get(setting));
    }

    public String fullName() {
        return Stream.of(firstName, lastName)
                .filter(name -> name != null && !name.isBlank())
                .map(String::trim)
                .collect(Collectors.joining(" "));
    }

    /** The name for people this donor has not accepted a request from. */
    public String publicName() {
        return showsName() ? fullName() : "Donor #%04d".formatted(Math.floorMod(id.hashCode(), 10_000));
    }

    public void markVerified() {
        this.isVerified = true;
    }

    public Set<Role> getRoles() {
        return roles;
    }

    public void setRoles(Set<Role> roles) {
        this.roles = roles;
    }

    public void addRole(Role role) {
        this.roles.add(role);
    }

    public void removeRole(Role role) {
        this.roles.remove(role);
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    /**
     * JPA entity equality based on identifier only.
     * Using mutable fields in equals/hashCode breaks JPA contract when entities
     * are detached and reattached or stored in collections.
     */
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof User user)) return false;
        // Only compare by ID - entities with null ID are only equal if same instance
        return id != null && id.equals(user.getId());
    }

    /**
     * Constant hashCode for JPA entities.
     * This ensures entity can be safely stored in HashSet/HashMap even before
     * ID is assigned (during persist) and after modifications.
     */
    @Override
    public int hashCode() {
        // Return constant to ensure consistent behavior across entity lifecycle
        return getClass().hashCode();
    }
}
