package com.bd.blooddonorfinder.modules.auth.domain.repository.auth;

import com.bd.blooddonorfinder.modules.auth.domain.model.OAuth2Account;
import com.bd.blooddonorfinder.modules.auth.domain.model.OAuth2Provider;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface OAuth2AccountRepository extends JpaRepository<OAuth2Account, UUID> {

    Optional<OAuth2Account> findByProviderAndProviderUserId(OAuth2Provider provider, String providerUserId);

    List<OAuth2Account> findByUserId(UUID userId);

    boolean existsByProviderAndProviderUserId(OAuth2Provider provider, String providerUserId);
}
