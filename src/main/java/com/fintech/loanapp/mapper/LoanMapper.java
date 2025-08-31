package com.fintech.loanapp.mapper;

import com.fintech.loanapp.dto.response.LoanDto;
import com.fintech.loanapp.entity.Loan;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class LoanMapper {
    
    @Autowired
    private UserMapper userMapper;
    
    @Autowired
    private AiReportMapper aiReportMapper;
    
    public LoanDto toDto(Loan loan) {
        if (loan == null) {
            return null;
        }
        
        return LoanDto.builder()
                .id(loan.getId())
                .type(loan.getType() != null ? loan.getType().name() : null)
                .amount(loan.getAmount())
                .durationMonths(loan.getDurationMonths())
                .interestRate(loan.getInterestRate())
                .monthlyEmi(loan.getMonthlyEmi())
                .totalAmount(loan.getTotalAmount())
                .status(loan.getStatus() != null ? loan.getStatus().name() : null)
                .purpose(loan.getPurpose())
                .employmentDetails(loan.getEmploymentDetails())
                .monthlyIncome(loan.getMonthlyIncome())
                .approvedBy(loan.getApprovedBy())
                .rejectionReason(loan.getRejectionReason())
                .createdAt(loan.getCreatedAt())
                .approvedAt(loan.getApprovedAt())
                .disbursedAt(loan.getDisbursedAt())
                .user(userMapper.toDto(loan.getUser()))
                .aiReport(loan.getAiReport() != null ? aiReportMapper.toDto(loan.getAiReport()) : null)
                .build();
    }
}