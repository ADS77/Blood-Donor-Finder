package com.bd.blooddonorfinder.modules.chat.application.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class QuickTemplateDto {
    private UUID id;
    private String category;
    private String textEn;
    private String textBn;
    private Integer displayOrder;
}
