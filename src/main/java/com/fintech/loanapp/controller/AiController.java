package com.fintech.loanapp.controller;

import com.fintech.loanapp.dto.response.AiReportDto;
import com.fintech.loanapp.dto.response.ApiResponse;
import com.fintech.loanapp.service.AiScoringService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/ai")
@RequiredArgsConstructor
@Tag(name = "AI Credit Scoring", description = "AI-powered credit scoring APIs")
@SecurityRequirement(name = "bearerAuth")
public class AiController {
    
    private final AiScoringService aiScoringService;
    
    @PostMapping("/score/{loanId}")
    @Operation(summary = "Generate AI credit score", description = "Generate AI-based credit score for a loan")
    @PreAuthorize("hasRole('LOAN_OFFICER') or hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<AiReportDto>> generateCreditScore(@PathVariable Long loanId) {
        log.info("Generating AI credit score for loan: {}", loanId);
        ApiResponse<AiReportDto> response = aiScoringService.generateCreditScore(loanId);
        return ResponseEntity.ok(response);
    }
    
    @GetMapping("/report/{loanId}")
    @Operation(summary = "Get AI report", description = "Get AI credit score report for a loan")
    @PreAuthorize("hasRole('LOAN_OFFICER') or hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<AiReportDto>> getAiReport(@PathVariable Long loanId) {
        log.info("Fetching AI report for loan: {}", loanId);
        ApiResponse<AiReportDto> response = aiScoringService.getAiReport(loanId);
        return ResponseEntity.ok(response);
    }
    
    @GetMapping("/reports/risk-level/{riskLevel}")
    @Operation(summary = "Get reports by risk level", description = "Get AI reports filtered by risk level")
    @PreAuthorize("hasRole('LOAN_OFFICER') or hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<List<AiReportDto>>> getReportsByRiskLevel(@PathVariable String riskLevel) {
        log.info("Fetching AI reports for risk level: {}", riskLevel);
        ApiResponse<List<AiReportDto>> response = aiScoringService.getAiReportsByRiskLevel(riskLevel);
        return ResponseEntity.ok(response);
    }
    
    @GetMapping("/statistics")
    @Operation(summary = "Get AI scoring statistics", description = "Get overall AI scoring statistics")
    @PreAuthorize("hasRole('LOAN_OFFICER') or hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getAiStatistics() {
        log.info("Fetching AI scoring statistics");
        ApiResponse<Map<String, Object>> response = aiScoringService.getAiScoreStatistics();
        return ResponseEntity.ok(response);
    }
}