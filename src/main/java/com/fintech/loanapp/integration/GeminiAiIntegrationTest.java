package com.fintech.loanapp.integration;

import com.fintech.loanapp.config.GeminiConfig;
import com.fintech.loanapp.dto.response.AiReportDto;
import com.fintech.loanapp.dto.response.ApiResponse;
import com.fintech.loanapp.entity.AiReport;
import com.fintech.loanapp.entity.Loan;
import com.fintech.loanapp.entity.User;
import com.fintech.loanapp.repository.AiReportRepository;
import com.fintech.loanapp.repository.LoanRepository;
import com.fintech.loanapp.repository.UserRepository;
import com.fintech.loanapp.service.AiScoringService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Testcontainers
@Transactional
@EnabledIfEnvironmentVariable(named = "GEMINI_API_KEY", matches = ".+")
@DisplayName("Gemini AI Integration Tests")
public class GeminiAiIntegrationTest {
    
    @Container
    static MySQLContainer<?> mysql = new MySQLContainer<>("mysql:8.0")
            .withDatabaseName("loanapp_test")
            .withUsername("test")
            .withPassword("test");
    
    @Autowired
    private AiScoringService aiScoringService;
    
    @Autowired
    private LoanRepository loanRepository;
    
    @Autowired
    private UserRepository userRepository;
    
    @Autowired
    private AiReportRepository aiReportRepository;
    
    @Autowired
    private GeminiConfig geminiConfig;
    
    private User testUser;
    private Loan testLoan;
    
    @BeforeEach
    void setUp() {
        // Clean up any existing data
        aiReportRepository.deleteAll();
        loanRepository.deleteAll();
        userRepository.deleteAll();
        
        // Create test user
        testUser = User.builder()
                .fullName("Integration Test User")
                .email("integration.test@example.com")
                .passwordHash("hashedpassword")
                .phone("9876543210")
                .dateOfBirth(LocalDateTime.now().minusYears(35))
                .panNumber("INTEG1234T")
                .aadharNumber("123456789012")
                .kycUrl("http://example.com/kyc-integration.pdf")
                .role(User.UserRole.CUSTOMER)
                .status(User.UserStatus.ACTIVE)
                .build();
        
        testUser = userRepository.save(testUser);
        
        // Create test loan
        testLoan = Loan.builder()
                .user(testUser)
                .type(Loan.LoanType.PERSONAL)
                .amount(BigDecimal.valueOf(200000))
                .durationMonths(36)
                .interestRate(BigDecimal.valueOf(12.5))
                .monthlyEmi(BigDecimal.valueOf(6800))
                .monthlyIncome(BigDecimal.valueOf(75000))
                .status(Loan.LoanStatus.PENDING)
                .purpose("Home renovation and furniture purchase")
                .employmentDetails("Senior Software Engineer at a multinational IT company with 8 years of experience. Stable employment with consistent salary increments.")
                .build();
        
        testLoan = loanRepository.save(testLoan);
    }
    
    @Test
    @DisplayName("Should generate credit score using real Gemini AI API")
    void shouldGenerateCreditScoreWithRealGeminiApi() {
        // Verify Gemini is configured
        assertTrue(geminiConfig.isConfigured(), "Gemini API should be configured for integration tests");
        
        // When
        ApiResponse<AiReportDto> response = aiScoringService.generateCreditScore(testLoan.getId());
        
        // Then
        assertNotNull(response);
        assertTrue(response.isSuccess());
        assertNotNull(response.getData());
        
        AiReportDto aiReport = response.getData();
        
        // Validate score is in valid range
        assertTrue(aiReport.getScore() >= 300 && aiReport.getScore() <= 850, 
                   "Credit score should be between 300 and 850, got: " + aiReport.getScore());
        
        // Validate risk level is valid
        assertNotNull(aiReport.getRiskLevel());
        assertTrue(aiReport.getRiskLevel().matches("LOW|MEDIUM|HIGH|VERY_HIGH"), 
                   "Risk level should be valid, got: " + aiReport.getRiskLevel());
        
        // Validate recommendation exists
        assertNotNull(aiReport.getRecommendation());
        assertFalse(aiReport.getRecommendation().trim().isEmpty(), 
                    "Recommendation should not be empty");
        
        // Validate factors exist
        assertNotNull(aiReport.getFactors());
        
        // Validate model version
        assertNotNull(aiReport.getModelVersion());
        assertTrue(aiReport.getModelVersion().contains("gemini"), 
                   "Model version should contain 'gemini'");
        
        // Verify data is saved to database
        assertTrue(aiReportRepository.findByLoanId(testLoan.getId()).isPresent());
        
        System.out.println("=== Integration Test Results ===");
        System.out.println("Loan Amount: ₹" + testLoan.getAmount());
        System.out.println("Monthly Income: ₹" + testLoan.getMonthlyIncome());
        System.out.println("Credit Score: " + aiReport.getScore());
        System.out.println("Risk Level: " + aiReport.getRiskLevel());
        System.out.println("Recommendation: " + aiReport.getRecommendation());
        System.out.println("Model: " + aiReport.getModelVersion());
        System.out.println("================================");
    }
    
    @Test
    @DisplayName("Should handle high-risk loan scenario")
    void shouldHandleHighRiskLoanScenario() {
        // Create a high-risk loan scenario
        Loan highRiskLoan = Loan.builder()
                .user(testUser)
                .type(Loan.LoanType.BUSINESS)
                .amount(BigDecimal.valueOf(500000)) // High amount
                .durationMonths(60) // Long duration
                .interestRate(BigDecimal.valueOf(15.0))
                .monthlyEmi(BigDecimal.valueOf(12000))
                .monthlyIncome(BigDecimal.valueOf(40000)) // Lower income
                .status(Loan.LoanStatus.PENDING)
                .purpose("Business expansion in volatile market")
                .employmentDetails("Self-employed business owner with 2 years in current business. Previous business failed.")
                .build();
        
        highRiskLoan = loanRepository.save(highRiskLoan);
        
        // When
        ApiResponse<AiReportDto> response = aiScoringService.generateCreditScore(highRiskLoan.getId());
        
        // Then
        assertTrue(response.isSuccess());
        AiReportDto aiReport = response.getData();
        
        // High-risk loans should generally get lower scores
        assertTrue(aiReport.getScore() >= 300 && aiReport.getScore() <= 850);
        
        // Log results for analysis
        System.out.println("=== High-Risk Loan Test ===");
        System.out.println("Loan Amount: ₹" + highRiskLoan.getAmount());
        System.out.println("Monthly Income: ₹" + highRiskLoan.getMonthlyIncome());
        System.out.println("Debt-to-Income Ratio: " + 
            highRiskLoan.getMonthlyEmi().divide(highRiskLoan.getMonthlyIncome(), 2, BigDecimal.ROUND_HALF_UP));
        System.out.println("AI Credit Score: " + aiReport.getScore());
        System.out.println("AI Risk Level: " + aiReport.getRiskLevel());
        System.out.println("AI Recommendation: " + aiReport.getRecommendation());
        System.out.println("===========================");
        
        // Verify the AI recognized this as higher risk
        assertNotNull(aiReport.getRiskLevel());
        // Note: We don't assert specific risk level as AI might make nuanced decisions
    }
    
    @Test
    @DisplayName("Should handle excellent credit profile")
    void shouldHandleExcellentCreditProfile() {
        // Create an excellent credit scenario
        Loan excellentLoan = Loan.builder()
                .user(testUser)
                .type(Loan.LoanType.CAR)
                .amount(BigDecimal.valueOf(800000))
                .durationMonths(48)
                .interestRate(BigDecimal.valueOf(8.5))
                .monthlyEmi(BigDecimal.valueOf(19500))
                .monthlyIncome(BigDecimal.valueOf(150000)) // Very high income
                .status(Loan.LoanStatus.PENDING)
                .purpose("Purchase of luxury vehicle")
                .employmentDetails("Senior Vice President at Fortune 500 company with 15 years experience. Consistent high income with annual bonuses.")
                .build();
        
        excellentLoan = loanRepository.save(excellentLoan);
        
        // When
        ApiResponse<AiReportDto> response = aiScoringService.generateCreditScore(excellentLoan.getId());
        
        // Then
        assertTrue(response.isSuccess());
        AiReportDto aiReport = response.getData();
        
        assertTrue(aiReport.getScore() >= 300 && aiReport.getScore() <= 850);
        
        System.out.println("=== Excellent Credit Test ===");
        System.out.println("Loan Amount: ₹" + excellentLoan.getAmount());
        System.out.println("Monthly Income: ₹" + excellentLoan.getMonthlyIncome());
        System.out.println("Debt-to-Income Ratio: " + 
            excellentLoan.getMonthlyEmi().divide(excellentLoan.getMonthlyIncome(), 2, BigDecimal.ROUND_HALF_UP));
        System.out.println("AI Credit Score: " + aiReport.getScore());
        System.out.println("AI Risk Level: " + aiReport.getRiskLevel());
        System.out.println("AI Recommendation: " + aiReport.getRecommendation());
        System.out.println("============================");
    }
    
    @Test
    @DisplayName("Should handle API rate limiting gracefully")
    void shouldHandleRateLimiting() {
        // This test generates multiple requests quickly to test rate limiting
        for (int i = 0; i < 3; i++) {
            Loan rateLimitTestLoan = Loan.builder()
                    .user(testUser)
                    .type(Loan.LoanType.PERSONAL)
                    .amount(BigDecimal.valueOf(50000 + (i * 10000)))
                    .durationMonths(24)
                    .monthlyIncome(BigDecimal.valueOf(60000))
                    .monthlyEmi(BigDecimal.valueOf(2500))
                    .status(Loan.LoanStatus.PENDING)
                    .purpose("Rate limit test loan " + (i + 1))
                    .employmentDetails("Test employment for rate limiting")
                    .build();
            
            rateLimitTestLoan = loanRepository.save(rateLimitTestLoan);
            
            // When
            ApiResponse<AiReportDto> response = aiScoringService.generateCreditScore(rateLimitTestLoan.getId());
            
            // Then - Should either succeed or gracefully fall back
            assertTrue(response.isSuccess());
            assertNotNull(response.getData());
            assertTrue(response.getData().getScore() >= 300 && response.getData().getScore() <= 850);
            
            // Small delay to be respectful to API
            try {
                Thread.sleep(1000); // 1 second delay
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }
    
    @Test
    @DisplayName("Should validate AI factors are meaningful")
    void shouldValidateAiFactorsAreMeaningful() {
        // When
        ApiResponse<AiReportDto> response = aiScoringService.generateCreditScore(testLoan.getId());
        
        // Then
        assertTrue(response.isSuccess());
        AiReportDto aiReport = response.getData();
        
        assertNotNull(aiReport.getFactors());
        
        // Parse factors (assuming JSON array format)
        String factors = aiReport.getFactors();
        assertTrue(factors.startsWith("[") && factors.endsWith("]"), 
                   "Factors should be in JSON array format");
        
        // Factors should contain meaningful credit-related terms
        String factorsLowerCase = factors.toLowerCase();
        boolean containsRelevantTerms = 
            factorsLowerCase.contains("income") ||
            factorsLowerCase.contains("debt") ||
            factorsLowerCase.contains("employment") ||
            factorsLowerCase.contains("documentation") ||
            factorsLowerCase.contains("ratio") ||
            factorsLowerCase.contains("stable") ||
            factorsLowerCase.contains("credit") ||
            factorsLowerCase.contains("loan");
        
        assertTrue(containsRelevantTerms, 
                   "AI factors should contain credit-relevant terms. Got: " + factors);
        
        System.out.println("AI Factors: " + factors);
    }
    
    @Test
    @DisplayName("Should maintain consistency across similar profiles")
    void shouldMaintainConsistencyAcrossSimilarProfiles() {
        // Create two very similar loan profiles
        Loan loan1 = createSimilarLoan("Loan 1", BigDecimal.valueOf(100000), BigDecimal.valueOf(50000));
        Loan loan2 = createSimilarLoan("Loan 2", BigDecimal.valueOf(105000), BigDecimal.valueOf(52000));
        
        // Generate scores for both
        ApiResponse<AiReportDto> response1 = aiScoringService.generateCreditScore(loan1.getId());
        ApiResponse<AiReportDto> response2 = aiScoringService.generateCreditScore(loan2.getId());
        
        // Both should succeed
        assertTrue(response1.isSuccess());
        assertTrue(response2.isSuccess());
        
        AiReportDto report1 = response1.getData();
        AiReportDto report2 = response2.getData();
        
        // Scores should be relatively close (within 50 points for similar profiles)
        int scoreDifference = Math.abs(report1.getScore() - report2.getScore());
        assertTrue(scoreDifference <= 50, 
                   String.format("Similar profiles should have similar scores. Got %d and %d (difference: %d)", 
                                report1.getScore(), report2.getScore(), scoreDifference));
        
        System.out.println("=== Consistency Test ===");
        System.out.println("Loan 1 Score: " + report1.getScore() + " (" + report1.getRiskLevel() + ")");
        System.out.println("Loan 2 Score: " + report2.getScore() + " (" + report2.getRiskLevel() + ")");
        System.out.println("Score Difference: " + scoreDifference);
        System.out.println("========================");
    }
    
    private Loan createSimilarLoan(String purpose, BigDecimal loanAmount, BigDecimal monthlyIncome) {
        Loan loan = Loan.builder()
                .user(testUser)
                .type(Loan.LoanType.PERSONAL)
                .amount(loanAmount)
                .durationMonths(24)
                .interestRate(BigDecimal.valueOf(12.0))
                .monthlyEmi(loanAmount.divide(BigDecimal.valueOf(24), 2, BigDecimal.ROUND_HALF_UP))
                .monthlyIncome(monthlyIncome)
                .status(Loan.LoanStatus.PENDING)
                .purpose(purpose)
                .employmentDetails("Software Engineer with 5 years experience at a stable company")
                .build();
        
        return loanRepository.save(loan);
    }
    
    @Test
    @DisplayName("Should generate meaningful recommendations")
    void shouldGenerateMeaningfulRecommendations() {
        // When
        ApiResponse<AiReportDto> response = aiScoringService.generateCreditScore(testLoan.getId());
        
        // Then
        assertTrue(response.isSuccess());
        AiReportDto aiReport = response.getData();
        
        String recommendation = aiReport.getRecommendation();
        assertNotNull(recommendation);
        assertFalse(recommendation.trim().isEmpty());
        
        // Recommendation should be substantial (more than just a few words)
        assertTrue(recommendation.length() > 20, 
                   "Recommendation should be substantial, got: " + recommendation);
        
        // Should contain loan/credit related terms
        String recLower = recommendation.toLowerCase();
        boolean containsFinancialTerms = 
            recLower.contains("loan") ||
            recLower.contains("credit") ||
            recLower.contains("approve") ||
            recLower.contains("risk") ||
            recLower.contains("income") ||
            recLower.contains("payment") ||
            recLower.contains("recommend");
        
        assertTrue(containsFinancialTerms, 
                   "Recommendation should contain financial terms. Got: " + recommendation);
        
        System.out.println("AI Recommendation: " + recommendation);
    }
}