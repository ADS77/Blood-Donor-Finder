package com.bd.blooddonorfinder.modules.chat.domain.model.chat;

import com.bd.blooddonorfinder.modules.request.domain.model.BloodRequest;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.chat.domain.model.ChatStatus;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * A private channel between a requester and the donor who accepted their blood
 * request. Created on demand through {@code ChatService.openChat}, never as a
 * side effect of acceptance — one chat per request and donor.
 */
@Entity
@Getter
@Setter
@Table(
    name = "chat",
    uniqueConstraints = @UniqueConstraint(
        name = "uk_chat_request_donor",
        columnNames = {"request_id", "donor_id"}
    )
)
public class Chat {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "request_id", nullable = false)
    private BloodRequest request;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "requester_id", nullable = false)
    private User requester;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "donor_id", nullable = false)
    private User donor;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ChatStatus status = ChatStatus.ACTIVE;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Version
    @Column(name = "version")
    @JsonIgnore
    private Long version;

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
    }

    /** True when the given user is one of the two participants. */
    public boolean hasParticipant(UUID userId) {
        return userId != null &&
                (userId.equals(requester.getId()) || userId.equals(donor.getId()));
    }

    /**
     * JPA entity equality based on identifier only.
     */
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Chat chat)) return false;
        return id != null && id.equals(chat.getId());
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
