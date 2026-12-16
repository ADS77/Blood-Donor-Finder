package com.bd.blooddonorfinder.modules.request.domain.repository;

import com.bd.blooddonorfinder.modules.request.domain.model.DonorQuestion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Repository
public interface DonorQuestionRepository extends JpaRepository<DonorQuestion, UUID> {

    List<DonorQuestion> findByInvitationIdInOrderByAskedAtAsc(Collection<UUID> invitationIds);

    List<DonorQuestion> findByRequesterIdAndAnsweredAtIsNullOrderByAskedAtAsc(UUID requesterId);

    @Query("SELECT COUNT(q) FROM DonorQuestion q WHERE q.requester.id = :requesterId AND q.answeredAt IS NULL")
    long countUnansweredByRequester(UUID requesterId);
}
