package com.fintech.loanapp.mapper;

import com.fintech.loanapp.dto.response.LoanDto;
import com.fintech.loanapp.entity.Loan;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE, uses = {UserMapper.class, AiReportMapper.class})
public interface LoanMapper {
    
    @Mapping(source = "type", target = "type", expression = "java(loan.getType().name())")
    @Mapping(source = "status", target = "status", expression = "java(loan.getStatus().name())")
    @Mapping(source = "user", target = "user")
    @Mapping(source = "aiReport", target = "aiReport")
    LoanDto toDto(Loan loan);
}