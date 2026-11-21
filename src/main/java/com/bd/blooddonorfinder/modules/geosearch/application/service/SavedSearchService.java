package com.bd.blooddonorfinder.modules.geosearch.application.service;

import com.bd.blooddonorfinder.modules.geosearch.application.dto.CreateSavedSearchRequest;
import com.bd.blooddonorfinder.modules.geosearch.application.dto.SavedSearchDto;
import com.bd.blooddonorfinder.modules.geosearch.domain.model.SavedSearch;
import com.bd.blooddonorfinder.modules.geosearch.domain.repository.SavedSearchRepository;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Slf4j
@RequiredArgsConstructor
public class SavedSearchService {

    private final SavedSearchRepository savedSearchRepository;
    private final UserRepository userRepository;
    private static final int MAX_SAVED_SEARCHES = 10;

    @Transactional
    public SavedSearchDto saveSearch(UUID userId, CreateSavedSearchRequest request) {
        // Check limit: max 10 saved searches per user
        long count = savedSearchRepository.countByUserId(userId);
        if (count >= MAX_SAVED_SEARCHES) {
            throw new RuntimeException("Maximum " + MAX_SAVED_SEARCHES + " saved searches allowed");
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found"));

        SavedSearch search = new SavedSearch();
        search.setUser(user);
        search.setName(request.getName());
        search.setSearchCriteria(request.getSearchCriteria());

        SavedSearch saved = savedSearchRepository.save(search);
        log.info("Saved search created by user {}: {}", userId, request.getName());

        return toDto(saved);
    }

    @Transactional(readOnly = true)
    public List<SavedSearchDto> getUserSavedSearches(UUID userId) {
        return savedSearchRepository.findByUserIdOrderByCreatedAtDesc(userId)
                .stream()
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    @Transactional
    public void deleteSavedSearch(UUID userId, UUID searchId) {
        if (!savedSearchRepository.existsByIdAndUserId(searchId, userId)) {
            throw new RuntimeException("Saved search not found or access denied");
        }
        savedSearchRepository.deleteByIdAndUserId(searchId, userId);
        log.info("Saved search {} deleted by user {}", searchId, userId);
    }

    private SavedSearchDto toDto(SavedSearch search) {
        return SavedSearchDto.builder()
                .id(search.getId())
                .name(search.getName())
                .searchCriteria(search.getSearchCriteria())
                .resultCount(search.getResultCount())
                .lastSearchedAt(search.getLastSearchedAt())
                .createdAt(search.getCreatedAt())
                .build();
    }
}
