package com.fintech.loanapp.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fintech.loanapp.dto.response.AiReportDto;
import com.fintech.loanapp.dto.response.ApiResponse;
import com.fintech.loanapp.entity.AiReport;
import com.fintech.loanapp.entity.Loan;
import com.fintech.loanapp.exception.BadRequestException;
import com.fintech.loanapp.exception.ResourceNotFoundException;
import com.fintech.loanapp.mapper.AiReportMapper;
import com.fintech.loanapp.repository.AiReportRepository;
import com.fintech.loanapp.repository.LoanRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

@Slf4j
@Service
@RequiredArgsConstructor
public class AiScoringService {
    
    private final LoanRepository loanRepository;
    private final AiReportRepository aiReportRepository;
    private final AiReportMapper aiReportMapper;
    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;
    
    @Value("${openai.api.key}")
    private String openaiApiKey;
    
    @Value("${openai.api.url}")
    private String openaiApiUrl;
    
    @Value("${openai.model}")
    private String model;
    
    @Transactional
    public ApiResponse<AiReportDto> generateCreditScore(Long loanId) {
        log.info("Generating AI credit score for loan: {}", loanId);
        
        Loan loan = loanRepository.findById(loanId)
                .orElseThrow(() -> new ResourceNotFoundException("Loan not found"));
        
        // Check if AI report already exists
        if (aiReportRepository.findByLoanId(loanId).isPresent()) {
            throw new BadRequestException("AI credit score already exists for this loan");
        }
        
        try {
            // Prepare loan data for AI analysis
            Map<String, Object> loanData = prepareLoanData(loan);
            
            // Call OpenAI API
            String aiResponse = callOpenAiApi(loanData);
            
            // Parse AI response
            CreditScoreResult scoreResult = parseAiResponse(aiResponse);
            
            // Create and save AI report
            AiReport aiReport = AiReport.builder()
                    .loan(loan)
                    .score(scoreResult.getScore())
                    .riskLevel(scoreResult.getRiskLevel())
                    .recommendation(scoreResult.getRecommendation())
                    .factors(scoreResult.getFactors())
                    .modelVersion("gpt-3.5-turbo-v1.0")
                    .build();
            
            aiReport = aiReportRepository.save(aiReport);
            
            AiReportDto aiReportDto = aiReportMapper.toDto(aiReport);
            
            log.info("AI credit score generated successfully for loan: {} with score: {}", loanId, scoreResult.getScore());
            
            return ApiResponse.success("AI credit score generated successfully", aiReportDto);
            
        } catch (Exception e) {
            log.error("Error generating AI credit score for loan: {}", loanId, e);
            throw new BadRequestException("Failed to generate AI credit score: " + e.getMessage());
        }
    }
    
    @Transactional
    public CompletableFuture<Void> generateCreditScoreAsync(Long loanId) {
        return CompletableFuture.runAsync(() -> {
            try {
                generateCreditScore(loanId);
            } catch (Exception e) {
                log.error("Async AI credit score generation failed for loan: {}", loanId, e);
            }
        });
    }
    
    @Transactional(readOnly = true)
    public ApiResponse<AiReportDto> getAiReport(Long loanId) {
        AiReport aiReport = aiReportRepository.findByLoanId(loanId)
                .orElseThrow(() -> new ResourceNotFoundException("AI report not found for loan: " + loanId));
        
        AiReportDto aiReportDto = aiReportMapper.toDto(aiReport);
        
        return ApiResponse.success(aiReportDto);
    }
    
    @Transactional(readOnly = true)
    public ApiResponse<List<AiReportDto>> getAiReportsByRiskLevel(String riskLevel) {
        AiReport.RiskLevel level = AiReport.RiskLevel.valueOf(riskLevel.toUpperCase());
        
        List<AiReport> aiReports = aiReportRepository.findByRiskLevel(level, null).getContent();
        List<AiReportDto> aiReportDtos = aiReports.stream()
                .map(aiReportMapper::toDto)
                .toList();
        
        return ApiResponse.success(aiReportDtos);
    }
    
    @Transactional(readOnly = true)
    public ApiResponse<Map<String, Object>> getAiScoreStatistics() {
        Double averageScore = aiReportRepository.getAverageScore();
        List<Object[]> riskDistribution = aiReportRepository.getRiskLevelDistribution();
        
        Map<String, Object> statistics = new HashMap<>();
        statistics.put("averageScore", averageScore != null ? averageScore : 0.0);
        statistics.put("totalReports", aiReportRepository.count());
        
        Map<String, Long> riskLevelCounts = new HashMap<>();
        for (Object[] row : riskDistribution) {
            riskLevelCounts.put(row[0].toString(), (Long) row[1]);
        }
        statistics.put("riskLevelDistribution", riskLevelCounts);
        
        return ApiResponse.success(statistics);
    }
    
    private Map<String, Object> prepareLoanData(Loan loan) {
        Map<String, Object> data = new HashMap<>();
        
        data.put("loanAmount", loan.getAmount());
        data.put("loanType", loan.getType().toString());
        data.put("durationMonths", loan.getDurationMonths());
        data.put("monthlyIncome", loan.getMonthlyIncome());
        data.put("employmentDetails", loan.getEmploymentDetails());
        data.put("purpose", loan.getPurpose());
        
        // User details
        data.put("userAge", calculateAge(loan.getUser().getDateOfBirth()));
        data.put("hasKyc", loan.getUser().getKycUrl() != null);
        data.put("hasPan", loan.getUser().getPanNumber() != null);
        data.put("hasAadhar", loan.getUser().getAadharNumber() != null);
        
        // Calculate debt-to-income ratio
        if (loan.getMonthlyIncome() != null && loan.getMonthlyIncome().compareTo(BigDecimal.ZERO) > 0) {
            double dtiRatio = loan.getMonthlyEmi().divide(loan.getMonthlyIncome(), 4, BigDecimal.ROUND_HALF_UP).doubleValue();
            data.put("debtToIncomeRatio", dtiRatio);
        }
        
        return data;
    }
    
    private Integer calculateAge(LocalDateTime dateOfBirth) {
        if (dateOfBirth == null) return null;
        
        LocalDateTime now = LocalDateTime.now();
        return now.getYear() - dateOfBirth.getYear();
    }
    
    private String callOpenAiApi(Map<String, Object> loanData) throws Exception {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(openaiApiKey);
        
        String prompt = buildCreditScorePrompt(loanData);
        
        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("model", model);
        requestBody.put("messages", List.of(
            Map.of("role", "system", "content", "You are a credit scoring expert. Analyze the loan application data and provide a credit score between 300-850, risk level (LOW/MEDIUM/HIGH/VERY_HIGH), recommendation, and key factors in JSON format."),
            Map.of("role", "user", "content", prompt)
        ));
        requestBody.put("max_tokens", 1000);
        requestBody.put("temperature", 0.3);
        
        HttpEntity<Map<String, Object>> request = new HttpEntity<>(requestBody, headers);
        
        log.info("Calling OpenAI API for credit scoring");
        ResponseEntity<String> response = restTemplate.exchange(
            openaiApiUrl, 
            HttpMethod.POST, 
            request, 
            String.class
        );
        
        if (response.getStatusCode() != HttpStatus.OK) {
            throw new RuntimeException("OpenAI API call failed with status: " + response.getStatusCode());
        }
        
        // Parse response to get the content
        JsonNode responseJson = objectMapper.readTree(response.getBody());
        return responseJson.path("choices").get(0).path("message").path("content").asText();
    }
    
    private String buildCreditScorePrompt(Map<String, Object> loanData) {
        StringBuilder prompt = new StringBuilder();
        prompt.append("Please analyze the following loan application data and provide a credit score analysis:\n\n");
        
        prompt.append("Loan Details:\n");
        prompt.append("- Loan Amount: ₹").append(loanData.get("loanAmount")).append("\n");
        prompt.append("- Loan Type: ").append(loanData.get("loanType")).append("\n");
        prompt.append("- Duration: ").append(loanData.get("durationMonths")).append(" months\n");
        prompt.append("- Monthly Income: ₹").append(loanData.get("monthlyIncome")).append("\n");
        prompt.append("- Purpose: ").append(loanData.get("purpose")).append("\n");
        
        if (loanData.get("debtToIncomeRatio") != null) {
            prompt.append("- Debt-to-Income Ratio: ").append(String.format("%.2f", loanData.get("debtToIncomeRatio"))).append("\n");
        }
        
        prompt.append("\nApplicant Profile:\n");
        if (loanData.get("userAge") != null) {
            prompt.append("- Age: ").append(loanData.get("userAge")).append(" years\n");
        }
        prompt.append("- KYC Completed: ").append(loanData.get("hasKyc")).append("\n");
        prompt.append("- PAN Available: ").append(loanData.get("hasPan")).append("\n");
        prompt.append("- Aadhar Available: ").append(loanData.get("hasAadhar")).append("\n");
        
        prompt.append("\nEmployment Details:\n");
        prompt.append("- ").append(loanData.get("employmentDetails")).append("\n");
        
        prompt.append("\nPlease provide your analysis in the following JSON format:\n");
        prompt.append("{\n");
        prompt.append("  \"score\": <credit_score_300_to_850>,\n");
        prompt.append("  \"riskLevel\": \"<LOW|MEDIUM|HIGH|VERY_HIGH>\",\n");
        prompt.append("  \"recommendation\": \"<detailed_recommendation_text>\",\n");
        prompt.append("  \"factors\": [\"<factor1>\", \"<factor2>\", \"<factor3>\"]\n");
        prompt.append("}\n");
        
        return prompt.toString();
    }
    
    private CreditScoreResult parseAiResponse(String aiResponse) throws Exception {
        try {
            // Find JSON content in the response
            String jsonContent = extractJsonFromResponse(aiResponse);
            
            JsonNode responseJson = objectMapper.readTree(jsonContent);
            
            Integer score = responseJson.path("score").asInt();
            String riskLevelStr = responseJson.path("riskLevel").asText().toUpperCase();
            String recommendation = responseJson.path("recommendation").asText();
            
            // Parse factors array
            JsonNode factorsNode = responseJson.path("factors");
            StringBuilder factorsJson = new StringBuilder("[");
            for (int i = 0; i < factorsNode.size(); i++) {
                if (i > 0) factorsJson.append(",");
                factorsJson.append("\"").append(factorsNode.get(i).asText()).append("\"");
            }
            factorsJson.append("]");
            
            // Validate score range
            if (score < 300 || score > 850) {
                throw new IllegalArgumentException("Invalid credit score: " + score);
            }
            
            AiReport.RiskLevel riskLevel = AiReport.RiskLevel.valueOf(riskLevelStr);
            
            return new CreditScoreResult(score, riskLevel, recommendation, factorsJson.toString());
            
        } catch (Exception e) {
            log.error("Error parsing AI response: {}", aiResponse, e);
            
            // Fallback scoring logic
            return generateFallbackScore();
        }
    }
    
    private String extractJsonFromResponse(String response) {
        // Find JSON content between { and }
        int startIndex = response.indexOf('{');
        int endIndex = response.lastIndexOf('}');
        
        if (startIndex != -1 && endIndex != -1 && endIndex > startIndex) {
            return response.substring(startIndex, endIndex + 1);
        }
        
        throw new IllegalArgumentException("No valid JSON found in AI response");
    }
    
    private CreditScoreResult generateFallbackScore() {
        log.warn("Using fallback credit scoring logic");
        
        // Simple fallback logic
        int score = 650; // Default moderate score
        AiReport.RiskLevel riskLevel = AiReport.RiskLevel.MEDIUM;
        String recommendation = "Unable to generate detailed AI analysis. Manual review recommended.";
        String factors = "[\"AI_ANALYSIS_UNAVAILABLE\", \"MANUAL_REVIEW_REQUIRED\"]";
        
        return new CreditScoreResult(score, riskLevel, recommendation, factors);
    }
    
    // Inner class to hold credit score result
    private static class CreditScoreResult {
        private final Integer score;
        private final AiReport.RiskLevel riskLevel;
        private final String recommendation;
        private final String factors;
        
        public CreditScoreResult(Integer score, AiReport.RiskLevel riskLevel, String recommendation, String factors) {
            this.score = score;
            this.riskLevel = riskLevel;
            this.recommendation = recommendation;
            this.factors = factors;
        }
        
        public Integer getScore() { return score; }
        public AiReport.RiskLevel getRiskLevel() { return riskLevel; }
        public String getRecommendation() { return recommendation; }
        public String getFactors() { return factors; }
    }
}