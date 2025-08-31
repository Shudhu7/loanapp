package com.fintech.loanapp.mapper;

import com.fintech.loanapp.dto.response.AiReportDto;
import com.fintech.loanapp.entity.AiReport;
import org.springframework.stereotype.Component;

@Component
public class AiReportMapper {
    
    public AiReportDto toDto(AiReport aiReport) {
        if (aiReport == null) {
            return null;
        }
        
        return AiReportDto.builder()
                .id(aiReport.getId())
                .score(aiReport.getScore())
                .riskLevel(aiReport.getRiskLevel() != null ? aiReport.getRiskLevel().name() : null)
                .recommendation(aiReport.getRecommendation())
                .factors(aiReport.getFactors())
                .modelVersion(aiReport.getModelVersion())
                .generatedAt(aiReport.getGeneratedAt())
                .build();
    }
}