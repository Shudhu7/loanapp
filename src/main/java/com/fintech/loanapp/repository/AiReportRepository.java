package com.fintech.loanapp.repository;

import com.fintech.loanapp.entity.AiReport;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface AiReportRepository extends JpaRepository<AiReport, Long> {
    
    Optional<AiReport> findByLoanId(Long loanId);
    
    Page<AiReport> findByRiskLevel(AiReport.RiskLevel riskLevel, Pageable pageable);
    
    @Query("SELECT AVG(ar.score) FROM AiReport ar")
    Double getAverageScore();
    
    @Query("SELECT COUNT(ar) FROM AiReport ar WHERE ar.riskLevel = :riskLevel")
    long countByRiskLevel(@Param("riskLevel") AiReport.RiskLevel riskLevel);
    
    @Query("SELECT ar FROM AiReport ar WHERE ar.score BETWEEN :minScore AND :maxScore")
    List<AiReport> findByScoreRange(@Param("minScore") Integer minScore, 
                                   @Param("maxScore") Integer maxScore);
    
    @Query("SELECT ar FROM AiReport ar WHERE ar.generatedAt BETWEEN :startDate AND :endDate")
    List<AiReport> findByGeneratedAtBetween(@Param("startDate") LocalDateTime startDate, 
                                           @Param("endDate") LocalDateTime endDate);
    
    @Query("SELECT ar.riskLevel, COUNT(ar) FROM AiReport ar GROUP BY ar.riskLevel")
    List<Object[]> getRiskLevelDistribution();
    
    @Query("SELECT ar FROM AiReport ar JOIN ar.loan l WHERE l.user.id = :userId")
    List<AiReport> findByUserId(@Param("userId") Long userId);
}