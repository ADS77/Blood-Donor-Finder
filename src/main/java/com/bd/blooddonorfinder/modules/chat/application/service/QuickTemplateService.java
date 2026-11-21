package com.bd.blooddonorfinder.modules.chat.application.service;

import com.bd.blooddonorfinder.modules.chat.application.dto.QuickTemplateDto;
import com.bd.blooddonorfinder.modules.chat.domain.model.QuickTemplate;
import com.bd.blooddonorfinder.modules.chat.domain.repository.QuickTemplateRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class QuickTemplateService {

    private final QuickTemplateRepository templateRepository;

    @Transactional(readOnly = true)
    public List<QuickTemplateDto> getAllTemplates() {
        return templateRepository.findByIsActiveTrueOrderByDisplayOrder()
                .stream()
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    private QuickTemplateDto toDto(QuickTemplate template) {
        return QuickTemplateDto.builder()
                .id(template.getId())
                .category(template.getCategory())
                .textEn(template.getTextEn())
                .textBn(template.getTextBn())
                .displayOrder(template.getDisplayOrder())
                .build();
    }
}
