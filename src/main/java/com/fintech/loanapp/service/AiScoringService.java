package com.fintech.loanapp.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fintech.loanapp.config.GeminiConfig;
import com.fintech.loanapp.dto.response.AiReportDto;
import com.fintech.loanapp.dto.response.ApiResponse;
import com.fintech.loanapp.entity.AiReport;
import com.fintech.loanapp.entity.Loan;
import com.fintech.loanapp.exception.BadRequestException;
import com.fintech.loanapp.exception.ResourceNotFoundException;
import com.fintech.loanapp.mapper.AiReportMapper;
import com.fintech.loanapp.repository.AiReportRepository;
import com.fintech.loanapp.repository.LoanRepository;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.*;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClientException;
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
    private final ObjectMapper objectMapper;
    private final GeminiConfig geminiConfig;
    private final RestTemplate restTemplate;
    
    // Circuit breaker and retry configuration names
    private static final String GEMINI_API_CB = "gemini-api";
    private static final String GEMINI_API_RETRY = "gemini-api";
    
    @Transactional
    @CircuitBreaker(name = GEMINI_API_CB, fallbackMethod = "generateFallbackScoreForException")
    @Retry(name = GEMINI_API_RETRY)
    public ApiResponse<AiReportDto> generateCreditScore(Long loanId) {
        log.info("Generating AI credit score for loan: {}", loanId);
        
        Loan loan = loanRepository.findById(loanId)
                .orElseThrow(() -> new ResourceNotFoundException("Loan not found"));
        
        // Check if AI report already exists
        if (aiReportRepository.findByLoanId(loanId).isPresent()) {
            throw new BadRequestException("AI credit score already exists for this loan");
        }
        
        CreditScoreResult scoreResult;
        
        if (geminiConfig.isConfigured()) {
            try {
                // Prepare loan data for AI analysis
                Map<String, Object> loanData = prepareLoanData(loan);
                
                // Call Gemini AI API with retry and circuit breaker
                String aiResponse = callGeminiApiWithResilience(loanData);
                
                // Parse AI response
                scoreResult = parseAiResponse(aiResponse);
                
                log.info("Gemini AI successfully generated score for loan: {}", loanId);
                
            } catch (Exception e) {
                log.warn("Gemini AI failed for loan: {}, falling back to rule-based scoring", loanId, e);
                scoreResult = generateFallbackScore(loan);
            }
        } else {
            log.info("Gemini AI not configured, using fallback scoring for loan: {}", loanId);
            scoreResult = generateFallbackScore(loan);
        }
        
        // Create and save AI report
        AiReport aiReport = AiReport.builder()
                .loan(loan)
                .score(scoreResult.getScore())
                .riskLevel(scoreResult.getRiskLevel())
                .recommendation(scoreResult.getRecommendation())
                .factors(scoreResult.getFactors())
                .modelVersion(scoreResult.getModelVersion())
                .build();
        
        aiReport = aiReportRepository.save(aiReport);
        AiReportDto aiReportDto = aiReportMapper.toDto(aiReport);
        
        String message = scoreResult.getModelVersion().contains("gemini") ? 
            "AI credit score generated successfully" : 
            "AI credit score generated using fallback logic";
        
        log.info("Credit score generated for loan: {} with score: {}", loanId, scoreResult.getScore());
        
        return ApiResponse.success(message, aiReportDto);
    }
    
    // Fallback method for circuit breaker
    public ApiResponse<AiReportDto> generateFallbackScoreForException(Long loanId, Exception ex) {
        log.warn("Circuit breaker activated for loan: {}, using fallback scoring", loanId, ex);
        
        Loan loan = loanRepository.findById(loanId)
                .orElseThrow(() -> new ResourceNotFoundException("Loan not found"));
        
        CreditScoreResult fallbackResult = generateFallbackScore(loan);
        
        AiReport aiReport = AiReport.builder()
                .loan(loan)
                .score(fallbackResult.getScore())
                .riskLevel(fallbackResult.getRiskLevel())
                .recommendation(fallbackResult.getRecommendation())
                .factors(fallbackResult.getFactors())
                .modelVersion("fallback-v1.0")
                .build();
        
        aiReport = aiReportRepository.save(aiReport);
        AiReportDto aiReportDto = aiReportMapper.toDto(aiReport);
        
        return ApiResponse.success("AI credit score generated using fallback logic", aiReportDto);
    }
    
    @Async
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
    
    private String callGeminiApiWithResilience(Map<String, Object> loanData) throws Exception {
        String apiUrl = geminiConfig.getBaseUrl() + geminiConfig.getGenerateContentUrl() + "?key=" + geminiConfig.getApiKey();
        
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("User-Agent", "LoanApp-AI-Scoring-Service/1.0");
        
        String prompt = buildAdvancedCreditScorePrompt(loanData);
        Map<String, Object> requestBody = buildOptimizedGeminiRequest(prompt);
        
        HttpEntity<Map<String, Object>> request = new HttpEntity<>(requestBody, headers);
        
        log.debug("Calling Gemini AI API for loan scoring");
        
        try {
            ResponseEntity<String> response = restTemplate.exchange(
                apiUrl, 
                HttpMethod.POST, 
                request, 
                String.class
            );
            
            if (response.getStatusCode() != HttpStatus.OK) {
                throw new RuntimeException("Gemini API call failed with status: " + response.getStatusCode());
            }
            
            return extractContentFromGeminiResponse(response.getBody());
            
        } catch (RestClientException e) {
            log.error("Gemini API error: {}", e.getMessage());
            throw new RuntimeException("Gemini API call failed: " + e.getMessage(), e);
        }
    }
    
    private Map<String, Object> buildOptimizedGeminiRequest(String prompt) {
        Map<String, Object> requestBody = new HashMap<>();
        
        // Enhanced system instruction for financial analysis
        Map<String, Object> systemInstruction = new HashMap<>();
        Map<String, Object> systemParts = new HashMap<>();
        systemParts.put("text", 
            "You are a senior credit risk analyst with 15+ years of experience in Indian financial markets. " +
            "Analyze loan applications considering Indian banking regulations, economic conditions, and " +
            "demographic factors. Provide precise credit scores (300-850), accurate risk assessments, " +
            "and actionable recommendations. Respond ONLY in valid JSON format without any markdown or additional text.");
        systemInstruction.put("parts", List.of(systemParts));
        
        // User content
        Map<String, Object> userContent = new HashMap<>();
        Map<String, Object> userParts = new HashMap<>();
        userParts.put("text", prompt);
        userContent.put("parts", List.of(userParts));
        
        requestBody.put("system_instruction", systemInstruction);
        requestBody.put("contents", List.of(userContent));
        
        // Optimized generation configuration
        Map<String, Object> generationConfig = new HashMap<>();
        generationConfig.put("temperature", 0.05); // Very low for consistent financial analysis
        generationConfig.put("maxOutputTokens", 1500);
        generationConfig.put("topP", 0.7);
        generationConfig.put("topK", 5);
        generationConfig.put("candidateCount", 1);
        
        requestBody.put("generationConfig", generationConfig);
        
        // Safety settings for financial content
        List<Map<String, Object>> safetySettings = List.of(
            Map.of("category", "HARM_CATEGORY_HARASSMENT", "threshold", "BLOCK_NONE"),
            Map.of("category", "HARM_CATEGORY_HATE_SPEECH", "threshold", "BLOCK_MEDIUM_AND_ABOVE"),
            Map.of("category", "HARM_CATEGORY_SEXUALLY_EXPLICIT", "threshold", "BLOCK_HIGH_AND_ABOVE"),
            Map.of("category", "HARM_CATEGORY_DANGEROUS_CONTENT", "threshold", "BLOCK_MEDIUM_AND_ABOVE")
        );
        
        requestBody.put("safetySettings", safetySettings);
        
        return requestBody;
    }
    
    private String buildAdvancedCreditScorePrompt(Map<String, Object> loanData) {
        StringBuilder prompt = new StringBuilder();
        prompt.append("CREDIT RISK ANALYSIS REQUEST\n");
        prompt.append("==========================\n\n");
        
        prompt.append("LOAN APPLICATION DETAILS:\n");
        prompt.append("• Loan Amount: ₹").append(loanData.get("loanAmount")).append("\n");
        prompt.append("• Loan Type: ").append(loanData.get("loanType")).append("\n");
        prompt.append("• Duration: ").append(loanData.get("durationMonths")).append(" months\n");
        prompt.append("• Monthly Income: ₹").append(loanData.get("monthlyIncome")).append("\n");
        prompt.append("• Purpose: ").append(loanData.get("purpose")).append("\n");
        
        if (loanData.get("debtToIncomeRatio") != null) {
            prompt.append("• Debt-to-Income Ratio: ").append(String.format("%.2f%%", (Double)loanData.get("debtToIncomeRatio") * 100)).append("\n");
        }
        
        prompt.append("\nAPPLICANT PROFILE:\n");
        if (loanData.get("userAge") != null) {
            prompt.append("• Age: ").append(loanData.get("userAge")).append(" years\n");
        }
        prompt.append("• KYC Status: ").append((Boolean)loanData.get("hasKyc") ? "Complete" : "Incomplete").append("\n");
        prompt.append("• PAN Card: ").append((Boolean)loanData.get("hasPan") ? "Available" : "Not Available").append("\n");
        prompt.append("• Aadhar Card: ").append((Boolean)loanData.get("hasAadhar") ? "Available" : "Not Available").append("\n");
        prompt.append("• Employment: ").append(loanData.get("employmentDetails")).append("\n");
        
        prompt.append("\nANALYSIS REQUIREMENTS:\n");
        prompt.append("1. Calculate credit score (300-850 range)\n");
        prompt.append("2. Determine risk level (LOW/MEDIUM/HIGH/VERY_HIGH)\n");
        prompt.append("3. Provide detailed recommendation for loan officer\n");
        prompt.append("4. Identify key contributing factors\n");
        prompt.append("5. Consider Indian market conditions and regulations\n");
        
        prompt.append("\nRESPOND IN EXACT JSON FORMAT:\n");
        prompt.append("{\n");
        prompt.append("  \"score\": <integer_300_to_850>,\n");
        prompt.append("  \"riskLevel\": \"<LOW|MEDIUM|HIGH|VERY_HIGH>\",\n");
        prompt.append("  \"recommendation\": \"<detailed_professional_recommendation>\",\n");
        prompt.append("  \"factors\": [\"<primary_factor>\", \"<secondary_factor>\", \"<tertiary_factor>\"]\n");
        prompt.append("}\n");
        
        return prompt.toString();
    }
    
    private String extractContentFromGeminiResponse(String response) throws Exception {
        JsonNode responseJson = objectMapper.readTree(response);
        
        // Check for errors
        if (responseJson.has("error")) {
            String errorMessage = responseJson.path("error").path("message").asText();
            String errorCode = responseJson.path("error").path("code").asText();
            throw new RuntimeException("Gemini API error [" + errorCode + "]: " + errorMessage);
        }
        
        // Extract content from candidates[0].content.parts[0].text
        JsonNode candidates = responseJson.path("candidates");
        if (candidates.isArray() && candidates.size() > 0) {
            JsonNode candidate = candidates.get(0);
            
            // Check finish reason
            String finishReason = candidate.path("finishReason").asText();
            if (!"STOP".equals(finishReason)) {
                log.warn("Gemini response finished with reason: {}", finishReason);
                if ("SAFETY".equals(finishReason)) {
                    throw new RuntimeException("Content filtered by Gemini safety settings");
                }
            }
            
            JsonNode content = candidate.path("content");
            JsonNode parts = content.path("parts");
            if (parts.isArray() && parts.size() > 0) {
                return parts.get(0).path("text").asText();
            }
        }
        
        throw new RuntimeException("Invalid or empty response from Gemini API");
    }
    
    private CreditScoreResult parseAiResponse(String aiResponse) throws Exception {
        try {
            // Clean and extract JSON
            String jsonContent = extractJsonFromResponse(aiResponse);
            JsonNode responseJson = objectMapper.readTree(jsonContent);
            
            // Validate required fields
            if (!responseJson.has("score") || !responseJson.has("riskLevel") || 
                !responseJson.has("recommendation") || !responseJson.has("factors")) {
                throw new IllegalArgumentException("AI response missing required fields");
            }
            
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
                log.warn("Invalid credit score from AI: {}, adjusting to valid range", score);
                score = Math.max(300, Math.min(850, score));
            }
            
            AiReport.RiskLevel riskLevel;
            try {
                riskLevel = AiReport.RiskLevel.valueOf(riskLevelStr);
            } catch (IllegalArgumentException e) {
                log.warn("Invalid risk level from AI: {}, defaulting to MEDIUM", riskLevelStr);
                riskLevel = AiReport.RiskLevel.MEDIUM;
            }
            
            // Validate recommendation quality
            if (recommendation == null || recommendation.trim().length() < 10) {
                recommendation = "AI provided limited analysis. Manual review recommended for comprehensive assessment.";
            }
            
            return new CreditScoreResult(score, riskLevel, recommendation, factorsJson.toString(), 
                                       geminiConfig.getModel() + "-v1.0");
            
        } catch (Exception e) {
            log.error("Error parsing AI response: {}", aiResponse, e);
            throw new RuntimeException("Failed to parse AI response", e);
        }
    }
    
    private String extractJsonFromResponse(String response) {
        // Remove markdown code blocks if present
        String cleaned = response.replaceAll("```json\\s*", "").replaceAll("```", "").trim();
        
        // Find JSON content between { and }
        int startIndex = cleaned.indexOf('{');
        int endIndex = cleaned.lastIndexOf('}');
        
        if (startIndex != -1 && endIndex != -1 && endIndex > startIndex) {
            return cleaned.substring(startIndex, endIndex + 1);
        }
        
        throw new IllegalArgumentException("No valid JSON found in AI response");
    }
    
    private CreditScoreResult generateFallbackScore(Loan loan) {
        log.info("Using enhanced fallback credit scoring for loan: {}", loan.getId());
        
        int score = 650; // Default moderate score
        AiReport.RiskLevel riskLevel = AiReport.RiskLevel.MEDIUM;
        String recommendation = "AI analysis unavailable. Comprehensive manual review recommended.";
        
        // Enhanced rule-based scoring algorithm
        if (loan.getMonthlyIncome() != null && loan.getAmount() != null) {
            
            // Calculate loan-to-income ratio
            BigDecimal loanToIncomeRatio = loan.getAmount().divide(loan.getMonthlyIncome(), 2, BigDecimal.ROUND_HALF_UP);
            
            // Calculate EMI-to-income ratio
            BigDecimal emiToIncomeRatio = loan.getMonthlyEmi().divide(loan.getMonthlyIncome(), 4, BigDecimal.ROUND_HALF_UP);
            
            // Age factor
            Integer userAge = calculateAge(loan.getUser().getDateOfBirth());
            int ageScore = 0;
            if (userAge != null) {
                if (userAge >= 25 && userAge <= 55) ageScore = 20; // Prime age
                else if (userAge >= 21 && userAge <= 65) ageScore = 10; // Acceptable age
            }
            
            // Documentation completeness
            int docScore = 0;
            if (loan.getUser().getKycUrl() != null) docScore += 15;
            if (loan.getUser().getPanNumber() != null) docScore += 10;
            if (loan.getUser().getAadharNumber() != null) docScore += 10;
            
            // Employment stability (basic heuristic)
            int empScore = 0;
            if (loan.getEmploymentDetails() != null) {
                String empDetails = loan.getEmploymentDetails().toLowerCase();
                if (empDetails.contains("senior") || empDetails.contains("manager") || 
                    empDetails.contains("years") || empDetails.contains("experience")) {
                    empScore = 15;
                } else if (empDetails.contains("engineer") || empDetails.contains("officer") || 
                          empDetails.contains("analyst")) {
                    empScore = 10;
                } else {
                    empScore = 5;
                }
            }
            
            // Base score calculation
            score = 500 + ageScore + docScore + empScore;
            
            // Adjust based on financial ratios
            if (emiToIncomeRatio.compareTo(BigDecimal.valueOf(0.3)) <= 0) { // EMI <= 30% of income
                score += 50;
                if (loanToIncomeRatio.compareTo(BigDecimal.valueOf(5)) <= 0) {
                    score += 70; // Excellent financial position
                    riskLevel = AiReport.RiskLevel.LOW;
                    recommendation = "Excellent financial profile. Low risk applicant with strong repayment capacity. " +
                                   "EMI-to-income ratio: " + emiToIncomeRatio.multiply(BigDecimal.valueOf(100)).setScale(1, BigDecimal.ROUND_HALF_UP) + "%. " +
                                   "Recommended for approval with standard terms.";
                } else if (loanToIncomeRatio.compareTo(BigDecimal.valueOf(8)) <= 0) {
                    score += 40; // Good financial position
                    riskLevel = AiReport.RiskLevel.LOW;
                    recommendation = "Good financial profile with manageable debt levels. " +
                                   "EMI represents " + emiToIncomeRatio.multiply(BigDecimal.valueOf(100)).setScale(1, BigDecimal.ROUND_HALF_UP) + "% of income. " +
                                   "Approved for standard loan terms with regular monitoring.";
                }
            } else if (emiToIncomeRatio.compareTo(BigDecimal.valueOf(0.5)) <= 0) { // EMI 30-50% of income
                score += 20;
                riskLevel = AiReport.RiskLevel.MEDIUM;
                recommendation = "Moderate risk profile. EMI represents " + 
                               emiToIncomeRatio.multiply(BigDecimal.valueOf(100)).setScale(1, BigDecimal.ROUND_HALF_UP) + "% of income. " +
                               "Consider shorter loan tenure or additional income verification. Regular payment monitoring recommended.";
            } else { // EMI > 50% of income
                score -= 30;
                riskLevel = AiReport.RiskLevel.HIGH;
                recommendation = "High risk due to elevated EMI-to-income ratio (" + 
                               emiToIncomeRatio.multiply(BigDecimal.valueOf(100)).setScale(1, BigDecimal.ROUND_HALF_UP) + "%). " +
                               "Requires co-applicant, collateral, or reduced loan amount. Enhanced monitoring essential.";
            }
            
            // Loan type adjustment
            switch (loan.getType()) {
                case HOME -> score += 10; // Home loans are typically lower risk
                case CAR -> score += 5;   // Car loans have asset backing
                case BUSINESS -> score -= 10; // Business loans are higher risk
                case PERSONAL -> score += 0; // No adjustment for personal loans
            }
            
            // Ensure score is within valid range
            score = Math.max(300, Math.min(850, score));
        }
        
        String factors = "[\"FALLBACK_SCORING\", \"INCOME_RATIO_ANALYSIS\", \"DOCUMENTATION_CHECK\", \"EMPLOYMENT_ASSESSMENT\", \"MANUAL_REVIEW_RECOMMENDED\"]";
        
        return new CreditScoreResult(score, riskLevel, recommendation, factors, "fallback-enhanced-v1.0");
    }
    
    // Enhanced inner class to hold credit score result
    private static class CreditScoreResult {
        private final Integer score;
        private final AiReport.RiskLevel riskLevel;
        private final String recommendation;
        private final String factors;
        private final String modelVersion;
        
        public CreditScoreResult(Integer score, AiReport.RiskLevel riskLevel, String recommendation, 
                               String factors, String modelVersion) {
            this.score = score;
            this.riskLevel = riskLevel;
            this.recommendation = recommendation;
            this.factors = factors;
            this.modelVersion = modelVersion;
        }
        
        public Integer getScore() { return score; }
        public AiReport.RiskLevel getRiskLevel() { return riskLevel; }
        public String getRecommendation() { return recommendation; }
        public String getFactors() { return factors; }
        public String getModelVersion() { return modelVersion; }
    }
}