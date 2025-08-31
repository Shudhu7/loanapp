package com.fintech.loanapp.repository;

import com.fintech.loanapp.entity.Loan;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface LoanRepository extends JpaRepository<Loan, Long> {
    
    Page<Loan> findByUserId(Long userId, Pageable pageable);
    
    Page<Loan> findByStatus(Loan.LoanStatus status, Pageable pageable);
    
    Page<Loan> findByType(Loan.LoanType type, Pageable pageable);
    
    Page<Loan> findByStatusAndType(Loan.LoanStatus status, Loan.LoanType type, Pageable pageable);
    
    Optional<Loan> findByIdAndUserId(Long id, Long userId);
    
    @Query("SELECT l FROM Loan l WHERE l.user.id = :userId AND l.status = :status")
    List<Loan> findByUserIdAndStatus(@Param("userId") Long userId, @Param("status") Loan.LoanStatus status);
    
    @Query("SELECT COUNT(l) FROM Loan l WHERE l.status = :status")
    long countByStatus(@Param("status") Loan.LoanStatus status);
    
    @Query("SELECT COUNT(l) FROM Loan l WHERE l.type = :type")
    long countByType(@Param("type") Loan.LoanType type);
    
    @Query("SELECT SUM(l.amount) FROM Loan l WHERE l.status = :status")
    BigDecimal sumAmountByStatus(@Param("status") Loan.LoanStatus status);
    
    @Query("SELECT l FROM Loan l WHERE l.status IN :statuses ORDER BY l.createdAt DESC")
    Page<Loan> findByStatusIn(@Param("statuses") List<Loan.LoanStatus> statuses, Pageable pageable);
    
    @Query("SELECT l FROM Loan l JOIN l.user u WHERE " +
           "(:userId IS NULL OR u.id = :userId) AND " +
           "(:status IS NULL OR l.status = :status) AND " +
           "(:type IS NULL OR l.type = :type)")
    Page<Loan> findWithFilters(@Param("userId") Long userId,
                              @Param("status") Loan.LoanStatus status,
                              @Param("type") Loan.LoanType type,
                              Pageable pageable);
    
    @Query("SELECT AVG(l.interestRate) FROM Loan l WHERE l.status = 'APPROVED'")
    Double getAverageInterestRate();
    
    @Query("SELECT l FROM Loan l WHERE l.createdAt BETWEEN :startDate AND :endDate")
    List<Loan> findByCreatedAtBetween(@Param("startDate") LocalDateTime startDate, 
                                     @Param("endDate") LocalDateTime endDate);
}