package com.fintech.loanapp.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DashboardDto {
    private Long totalLoans;
    private Long approvedLoans;
    private Long rejectedLoans;
    private Long activeLoans;
    private BigDecimal totalDisbursedAmount;
    private BigDecimal totalOutstandingAmount;
    private BigDecimal totalCollectedAmount;
    private Long overduePayments;
    private Double averageScore;
    
    private LoanStatsByType loanStatsByType;
    private PaymentStats paymentStats;
    
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class LoanStatsByType {
        private Long personal;
        private Long car;
        private Long home;
        private Long business;
    }
    
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PaymentStats {
        private Long totalPayments;
        private Long paidPayments;
        private Long overduePayments;
        private Long failedPayments;
        private BigDecimal totalPaidAmount;
    }
}
