package com.fintech.loanapp.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "ai_reports", indexes = {
    @Index(name = "idx_ai_report_loan", columnList = "loan_id"),
    @Index(name = "idx_ai_report_score", columnList = "score")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AiReport {
    
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @Column(name = "score", nullable = false)
    private Integer score; // 300-850
    
    @Column(name = "risk_level", nullable = false)
    @Enumerated(EnumType.STRING)
    private RiskLevel riskLevel;
    
    @Column(name = "recommendation", columnDefinition = "TEXT")
    private String recommendation;
    
    @Column(name = "factors", columnDefinition = "JSON")
    private String factors; // JSON string of contributing factors
    
    @Column(name = "model_version")
    private String modelVersion;
    
    @CreationTimestamp
    @Column(name = "generated_at", nullable = false, updatable = false)
    private LocalDateTime generatedAt;
    
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "loan_id", nullable = false)
    private Loan loan;
    
    public enum RiskLevel {
        LOW, MEDIUM, HIGH, VERY_HIGH
    }
}
