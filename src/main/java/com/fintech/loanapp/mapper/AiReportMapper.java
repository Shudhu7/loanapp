package com.fintech.loanapp.mapper;

import com.fintech.loanapp.dto.response.AiReportDto;
import com.fintech.loanapp.entity.AiReport;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface AiReportMapper {
    
    @Mapping(source = "riskLevel", target = "riskLevel", expression = "java(aiReport.getRiskLevel().name())")
    AiReportDto toDto(AiReport aiReport);
}