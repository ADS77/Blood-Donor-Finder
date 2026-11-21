package com.bd.blooddonorfinder.modules.chat.domain.repository;

import com.bd.blooddonorfinder.modules.chat.domain.model.QuickTemplate;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface QuickTemplateRepository extends JpaRepository<QuickTemplate, UUID> {

    @Cacheable(value = "quickTemplates", key = "'all'")
    List<QuickTemplate> findByIsActiveTrueOrderByDisplayOrder();

    List<QuickTemplate> findByCategoryAndIsActiveTrueOrderByDisplayOrder(String category);
}
