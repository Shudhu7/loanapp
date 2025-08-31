package com.fintech.loanapp.repository;

import com.fintech.loanapp.entity.Payment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, Long> {
    
    List<Payment> findByLoanIdOrderByEmiNumberAsc(Long loanId);
    
    Page<Payment> findByLoanId(Long loanId, Pageable pageable);
    
    Page<Payment> findByStatus(Payment.PaymentStatus status, Pageable pageable);
    
    Optional<Payment> findByLoanIdAndEmiNumber(Long loanId, Integer emiNumber);
    
    @Query("SELECT p FROM Payment p WHERE p.loan.user.id = :userId")
    Page<Payment> findByUserId(@Param("userId") Long userId, Pageable pageable);
    
    @Query("SELECT p FROM Payment p WHERE p.status = 'PENDING' AND p.dueDate < CURRENT_DATE")
    List<Payment> findOverduePayments();
    
    @Query("SELECT p FROM Payment p WHERE p.status = 'PENDING' AND p.dueDate = :date")
    List<Payment> findPaymentsDueOn(@Param("date") LocalDate date);
    
    @Query("SELECT p FROM Payment p WHERE p.status = 'PENDING' AND " +
           "p.dueDate BETWEEN :startDate AND :endDate")
    List<Payment> findPaymentsDueBetween(@Param("startDate") LocalDate startDate, 
                                        @Param("endDate") LocalDate endDate);
    
    @Query("SELECT COUNT(p) FROM Payment p WHERE p.status = :status")
    long countByStatus(@Param("status") Payment.PaymentStatus status);
    
    @Query("SELECT SUM(p.amount) FROM Payment p WHERE p.status = 'PAID'")
    BigDecimal getTotalPaidAmount();
    
    @Query("SELECT SUM(p.amount) FROM Payment p WHERE p.status = 'PENDING'")
    BigDecimal getTotalOutstandingAmount();
    
    @Query("SELECT p FROM Payment p JOIN p.loan l WHERE " +
           "l.user.id = :userId AND p.status = :status")
    List<Payment> findByUserIdAndStatus(@Param("userId") Long userId, 
                                       @Param("status") Payment.PaymentStatus status);
    
    Optional<Payment> findByTransactionId(String transactionId);
}