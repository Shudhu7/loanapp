package com.fintech.loanapp.service;

import com.fintech.loanapp.dto.response.ApiResponse;
import com.fintech.loanapp.dto.response.DashboardDto;
import com.fintech.loanapp.entity.Loan;
import com.fintech.loanapp.entity.Payment;
import com.fintech.loanapp.entity.User;
import com.fintech.loanapp.exception.ResourceNotFoundException;
import com.fintech.loanapp.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class AdminService {
    
    private final UserRepository userRepository;
    private final LoanRepository loanRepository;
    private final PaymentRepository paymentRepository;
    private final AiReportRepository aiReportRepository;
    private final AuthService authService;
    
    @Transactional(readOnly = true)
    public ApiResponse<DashboardDto> getDashboardData() {
        log.info("Generating admin dashboard data");
        
        // Loan statistics
        long totalLoans = loanRepository.count();
        long approvedLoans = loanRepository.countByStatus(Loan.LoanStatus.APPROVED);
        long rejectedLoans = loanRepository.countByStatus(Loan.LoanStatus.REJECTED);
        long activeLoans = loanRepository.countByStatus(Loan.LoanStatus.DISBURSED);
        
        BigDecimal totalDisbursedAmount = loanRepository.sumAmountByStatus(Loan.LoanStatus.DISBURSED);
        BigDecimal totalApprovedAmount = loanRepository.sumAmountByStatus(Loan.LoanStatus.APPROVED);
        
        // Payment statistics
        BigDecimal totalCollectedAmount = paymentRepository.getTotalPaidAmount();
        BigDecimal totalOutstandingAmount = paymentRepository.getTotalOutstandingAmount();
        long overduePayments = paymentRepository.countByStatus(Payment.PaymentStatus.OVERDUE);
        
        // Loan statistics by type
        DashboardDto.LoanStatsByType loanStatsByType = DashboardDto.LoanStatsByType.builder()
                .personal(loanRepository.countByType(Loan.LoanType.PERSONAL))
                .car(loanRepository.countByType(Loan.LoanType.CAR))
                .home(loanRepository.countByType(Loan.LoanType.HOME))
                .business(loanRepository.countByType(Loan.LoanType.BUSINESS))
                .build();
        
        // Payment statistics
        DashboardDto.PaymentStats paymentStats = DashboardDto.PaymentStats.builder()
                .totalPayments(paymentRepository.count())
                .paidPayments(paymentRepository.countByStatus(Payment.PaymentStatus.PAID))
                .overduePayments(paymentRepository.countByStatus(Payment.PaymentStatus.OVERDUE))
                .failedPayments(paymentRepository.countByStatus(Payment.PaymentStatus.FAILED))
                .totalPaidAmount(totalCollectedAmount)
                .build();
        
        // AI scoring statistics
        Double averageScore = aiReportRepository.getAverageScore();
        
        DashboardDto dashboardData = DashboardDto.builder()
                .totalLoans(totalLoans)
                .approvedLoans(approvedLoans)
                .rejectedLoans(rejectedLoans)
                .activeLoans(activeLoans)
                .totalDisbursedAmount(totalDisbursedAmount != null ? totalDisbursedAmount : BigDecimal.ZERO)
                .totalOutstandingAmount(totalOutstandingAmount != null ? totalOutstandingAmount : BigDecimal.ZERO)
                .totalCollectedAmount(totalCollectedAmount != null ? totalCollectedAmount : BigDecimal.ZERO)
                .overduePayments(overduePayments)
                .averageScore(averageScore != null ? averageScore : 0.0)
                .loanStatsByType(loanStatsByType)
                .paymentStats(paymentStats)
                .build();
        
        return ApiResponse.success(dashboardData);
    }
    
    @Transactional(readOnly = true)
    public ApiResponse<Map<String, Object>> getSystemStatistics(LocalDateTime startDate, LocalDateTime endDate) {
        log.info("Generating system statistics from {} to {}", startDate, endDate);
        
        Map<String, Object> statistics = new HashMap<>();
        
        // User statistics
        statistics.put("totalUsers", userRepository.count());
        statistics.put("activeUsers", userRepository.countByStatus(User.UserStatus.ACTIVE));
        statistics.put("lockedUsers", userRepository.countByStatus(User.UserStatus.LOCKED));
        statistics.put("unverifiedUsers", userRepository.countByStatus(User.UserStatus.UNVERIFIED));
        
        // Loan statistics
        statistics.put("totalLoans", loanRepository.count());
        statistics.put("pendingLoans", loanRepository.countByStatus(Loan.LoanStatus.PENDING));
        statistics.put("approvedLoans", loanRepository.countByStatus(Loan.LoanStatus.APPROVED));
        statistics.put("disbursedLoans", loanRepository.countByStatus(Loan.LoanStatus.DISBURSED));
        statistics.put("rejectedLoans", loanRepository.countByStatus(Loan.LoanStatus.REJECTED));
        statistics.put("closedLoans", loanRepository.countByStatus(Loan.LoanStatus.CLOSED));
        
        // Financial statistics
        statistics.put("totalDisbursedAmount", loanRepository.sumAmountByStatus(Loan.LoanStatus.DISBURSED));
        statistics.put("totalOutstandingAmount", paymentRepository.getTotalOutstandingAmount());
        statistics.put("totalCollectedAmount", paymentRepository.getTotalPaidAmount());
        statistics.put("averageInterestRate", loanRepository.getAverageInterestRate());
        
        // AI statistics
        statistics.put("totalAiReports", aiReportRepository.count());
        statistics.put("averageAiScore", aiReportRepository.getAverageScore());
        
        return ApiResponse.success(statistics);
    }
    
    @Transactional
    public ApiResponse<String> lockUser(Long userId) {
        log.info("Locking user account: {}", userId);
        
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        
        user.setStatus(User.UserStatus.LOCKED);
        user.setLockedUntil(LocalDateTime.now().plusDays(30)); // Lock for 30 days
        userRepository.save(user);
        
        log.info("User account locked successfully: {}", userId);
        
        return ApiResponse.success("User account locked successfully");
    }
    
    @Transactional
    public ApiResponse<String> unlockUser(Long userId) {
        log.info("Unlocking user account: {}", userId);
        
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        
        user.setStatus(User.UserStatus.ACTIVE);
        user.setLockedUntil(null);
        user.setFailedLoginAttempts(0);
        userRepository.save(user);
        
        log.info("User account unlocked successfully: {}", userId);
        
        return ApiResponse.success("User account unlocked successfully");
    }
    
    @Transactional
    public ApiResponse<String> cleanupExpiredTokens() {
        log.info("Starting cleanup of expired tokens");
        
        authService.cleanupExpiredTokens();
        
        return ApiResponse.success("Expired tokens cleaned up successfully");
    }
}