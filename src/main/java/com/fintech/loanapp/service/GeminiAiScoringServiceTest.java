package com.fintech.loanapp.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fintech.loanapp.config.GeminiConfig;
import com.fintech.loanapp.dto.response.AiReportDto;
import com.fintech.loanapp.dto.response.ApiResponse;
import com.fintech.loanapp.entity.AiReport;
import com.fintech.loanapp.entity.Loan;
import com.fintech.loanapp.entity.User;
import com.fintech.loanapp.exception.BadRequestException;
import com.fintech.loanapp.exception.ResourceNotFoundException;
import com.fintech.loanapp.mapper.AiReportMapper;
import com.fintech.loanapp.repository.AiReportRepository;
import com.fintech.loanapp.repository.LoanRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Gemini AI Scoring Service Tests")
class GeminiAiScoringServiceTest {
    
    @Mock private LoanRepository loanRepository;
    @Mock private AiReportRepository aiReportRepository;
    @Mock private AiReportMapper aiReportMapper;
    @Mock private ObjectMapper objectMapper;
    @Mock private GeminiConfig geminiConfig;
    @Mock private WebClient geminiWebClient;
    @Mock private WebClient.RequestBodyUriSpec requestBodyUriSpec;
    @Mock private WebClient.RequestBodySpec requestBodySpec;
    @Mock private WebClient.ResponseSpec responseSpec;
    
    @InjectMocks
    private AiScoringService aiScoringService;
    
    private Loan testLoan;
    private User testUser;
    private AiReport testAiReport;
    private AiReportDto testAiReportDto;
    
    @BeforeEach
    void setUp() {
        setupTestData();
        setupMockDefaults();
    }
    
    private void setupTestData() {
        testUser = User.builder()
                .id(1L)
                .fullName("John Doe")
                .email("john@example.com")
                .dateOfBirth(LocalDateTime.now().minusYears(30))
                .panNumber("ABCDE1234F")
                .aadharNumber("123456789012")
                .kycUrl("http://example.com/kyc.pdf")
                .build();
        
        testLoan = Loan.builder()
                .id(1L)
                .type(Loan.LoanType.PERSONAL)
                .amount(BigDecimal.valueOf(100000))
                .durationMonths(24)
                .monthlyIncome(BigDecimal.valueOf(50000))
                .monthlyEmi(BigDecimal.valueOf(4500))
                .employmentDetails("Senior Software Engineer")
                .purpose("Home renovation")
                .user(testUser)
                .build();
        
        testAiReport = AiReport.builder()
                .id(1L)
                .loan(testLoan)
                .score(720)
                .riskLevel(AiReport.RiskLevel.LOW)
                .recommendation("Excellent credit profile")
                .factors("[\"STABLE_INCOME\", \"LOW_DTI_RATIO\"]")
                .modelVersion("gemini-1.5-pro-v1.0")
                .generatedAt(LocalDateTime.now())
                .build();
        
        testAiReportDto = AiReportDto.builder()
                .id(1L)
                .score(720)
                .riskLevel("LOW")
                .recommendation("Excellent credit profile")
                .factors("[\"STABLE_INCOME\", \"LOW_DTI_RATIO\"]")
                .modelVersion("gemini-1.5-pro-v1.0")
                .generatedAt(LocalDateTime.now())
                .build();
    }
    
    private void setupMockDefaults() {
        when(geminiConfig.isConfigured()).thenReturn(true);
        when(geminiConfig.getModel()).thenReturn("gemini-1.5-pro");
        when(geminiConfig.getGenerateContentUrl()).thenReturn("/v1beta/models/gemini-1.5-pro:generateContent");
        when(geminiConfig.getApiKey()).thenReturn("test-api-key");
    }
    
    @Nested
    @DisplayName("Credit Score Generation Tests")
    class CreditScoreGenerationTests {
        
        @Test
        @DisplayName("Should generate credit score successfully with Gemini AI")
        void shouldGenerateCreditScoreSuccessfully() throws Exception {
            // Given
            when(loanRepository.findById(1L)).thenReturn(Optional.of(testLoan));
            when(aiReportRepository.findByLoanId(1L)).thenReturn(Optional.empty());
            
            setupSuccessfulGeminiCall();
            when(aiReportRepository.save(any(AiReport.class))).thenReturn(testAiReport);
            when(aiReportMapper.toDto(testAiReport)).thenReturn(testAiReportDto);
            
            // When
            ApiResponse<AiReportDto> result = aiScoringService.generateCreditScore(1L);
            
            // Then
            assertNotNull(result);
            assertTrue(result.isSuccess());
            assertEquals("AI credit score generated successfully", result.getMessage());
            assertNotNull(result.getData());
            assertEquals(720, result.getData().getScore());
            assertEquals("LOW", result.getData().getRiskLevel());
            
            verify(loanRepository).findById(1L);
            verify(aiReportRepository).findByLoanId(1L);
            verify(aiReportRepository).save(any(AiReport.class));
            verify(geminiWebClient).post();
        }
        
        @Test
        @DisplayName("Should use fallback scoring when Gemini AI is not configured")
        void shouldUseFallbackWhenNotConfigured() {
            // Given
            when(loanRepository.findById(1L)).thenReturn(Optional.of(testLoan));
            when(aiReportRepository.findByLoanId(1L)).thenReturn(Optional.empty());
            when(geminiConfig.isConfigured()).thenReturn(false);
            
            AiReport fallbackReport = AiReport.builder()
                    .id(1L)
                    .loan(testLoan)
                    .score(680)
                    .riskLevel(AiReport.RiskLevel.MEDIUM)
                    .recommendation("Moderate income to loan ratio. Medium risk applicant.")
                    .factors("[\"FALLBACK_SCORING\", \"INCOME_TO_LOAN_RATIO\"]")
                    .modelVersion("fallback-v1.0")
                    .build();
            
            AiReportDto fallbackDto = AiReportDto.builder()
                    .score(680)
                    .riskLevel("MEDIUM")
                    .build();
            
            when(aiReportRepository.save(any(AiReport.class))).thenReturn(fallbackReport);
            when(aiReportMapper.toDto(fallbackReport)).thenReturn(fallbackDto);
            
            // When
            ApiResponse<AiReportDto> result = aiScoringService.generateCreditScore(1L);
            
            // Then
            assertNotNull(result);
            assertTrue(result.isSuccess());
            assertEquals("AI credit score generated using fallback logic", result.getMessage());
            assertEquals(680, result.getData().getScore());
            assertEquals("MEDIUM", result.getData().getRiskLevel());
            
            verify(geminiWebClient, never()).post();
        }
        
        @Test
        @DisplayName("Should handle Gemini API errors gracefully")
        void shouldHandleGeminiApiErrors() {
            // Given
            when(loanRepository.findById(1L)).thenReturn(Optional.of(testLoan));
            when(aiReportRepository.findByLoanId(1L)).thenReturn(Optional.empty());
            
            setupFailedGeminiCall();
            
            AiReport fallbackReport = AiReport.builder()
                    .loan(testLoan)
                    .score(650)
                    .riskLevel(AiReport.RiskLevel.MEDIUM)
                    .modelVersion("fallback-v1.0")
                    .build();
            
            when(aiReportRepository.save(any(AiReport.class))).thenReturn(fallbackReport);
            when(aiReportMapper.toDto(fallbackReport)).thenReturn(
                AiReportDto.builder().score(650).riskLevel("MEDIUM").build()
            );
            
            // When
            ApiResponse<AiReportDto> result = aiScoringService.generateCreditScore(1L);
            
            // Then
            assertNotNull(result);
            assertTrue(result.isSuccess());
            assertEquals("AI credit score generated using fallback logic", result.getMessage());
            assertEquals(650, result.getData().getScore());
            
            verify(aiReportRepository).save(any(AiReport.class));
        }
        
        @Test
        @DisplayName("Should throw exception when loan not found")
        void shouldThrowExceptionWhenLoanNotFound() {
            // Given
            when(loanRepository.findById(1L)).thenReturn(Optional.empty());
            
            // When & Then
            assertThrows(ResourceNotFoundException.class, () -> {
                aiScoringService.generateCreditScore(1L);
            });
            
            verify(aiReportRepository, never()).save(any());
        }
        
        @Test
        @DisplayName("Should throw exception when AI report already exists")
        void shouldThrowExceptionWhenReportExists() {
            // Given
            when(loanRepository.findById(1L)).thenReturn(Optional.of(testLoan));
            when(aiReportRepository.findByLoanId(1L)).thenReturn(Optional.of(testAiReport));
            
            // When & Then
            assertThrows(BadRequestException.class, () -> {
                aiScoringService.generateCreditScore(1L);
            });
            
            verify(aiReportRepository, never()).save(any());
        }
    }
    
    @Nested
    @DisplayName("AI Response Parsing Tests")
    class AiResponseParsingTests {
        
        @Test
        @DisplayName("Should parse valid Gemini response correctly")
        void shouldParseValidResponse() throws Exception {
            // This would be tested through integration or with reflection
            // Testing the private parseAiResponse method indirectly through public methods
            
            when(loanRepository.findById(1L)).thenReturn(Optional.of(testLoan));
            when(aiReportRepository.findByLoanId(1L)).thenReturn(Optional.empty());
            
            String validGeminiResponse = """
                {
                    "candidates": [{
                        "content": {
                            "parts": [{
                                "text": "{\\"score\\": 750, \\"riskLevel\\": \\"LOW\\", \\"recommendation\\": \\"Excellent profile\\", \\"factors\\": [\\"GOOD_INCOME\\", \\"LOW_DEBT\\"]}"
                            }]
                        },
                        "finishReason": "STOP"
                    }]
                }
                """;
            
            setupGeminiCallWithResponse(validGeminiResponse);
            
            when(aiReportRepository.save(any(AiReport.class))).thenAnswer(invocation -> {
                AiReport report = invocation.getArgument(0);
                assertEquals(750, report.getScore());
                assertEquals(AiReport.RiskLevel.LOW, report.getRiskLevel());
                return report;
            });
            
            when(aiReportMapper.toDto(any())).thenReturn(
                AiReportDto.builder().score(750).riskLevel("LOW").build()
            );
            
            // When
            ApiResponse<AiReportDto> result = aiScoringService.generateCreditScore(1L);
            
            // Then
            assertTrue(result.isSuccess());
            assertEquals(750, result.getData().getScore());
        }
        
        @Test
        @DisplayName("Should handle invalid score ranges")
        void shouldHandleInvalidScoreRanges() throws Exception {
            when(loanRepository.findById(1L)).thenReturn(Optional.of(testLoan));
            when(aiReportRepository.findByLoanId(1L)).thenReturn(Optional.empty());
            
            String invalidScoreResponse = """
                {
                    "candidates": [{
                        "content": {
                            "parts": [{
                                "text": "{\\"score\\": 900, \\"riskLevel\\": \\"LOW\\", \\"recommendation\\": \\"Test\\", \\"factors\\": [\\"TEST\\"]}"
                            }]
                        },
                        "finishReason": "STOP"
                    }]
                }
                """;
            
            setupGeminiCallWithResponse(invalidScoreResponse);
            
            // Should fall back to default scoring
            when(aiReportRepository.save(any(AiReport.class))).thenAnswer(invocation -> {
                AiReport report = invocation.getArgument(0);
                assertTrue(report.getScore() >= 300 && report.getScore() <= 850);
                return report;
            });
            
            when(aiReportMapper.toDto(any())).thenReturn(
                AiReportDto.builder().score(650).riskLevel("MEDIUM").build()
            );
            
            // When
            ApiResponse<AiReportDto> result = aiScoringService.generateCreditScore(1L);
            
            // Then
            assertTrue(result.isSuccess());
            assertTrue(result.getData().getScore() >= 300 && result.getData().getScore() <= 850);
        }
    }
    
    @Nested
    @DisplayName("Async Processing Tests")
    class AsyncProcessingTests {
        
        @Test
        @DisplayName("Should handle async credit score generation")
        void shouldHandleAsyncGeneration() {
            // Given
            when(loanRepository.findById(1L)).thenReturn(Optional.of(testLoan));
            when(aiReportRepository.findByLoanId(1L)).thenReturn(Optional.empty());
            when(geminiConfig.isConfigured()).thenReturn(false); // Use fallback for simplicity
            
            when(aiReportRepository.save(any(AiReport.class))).thenReturn(testAiReport);
            when(aiReportMapper.toDto(any())).thenReturn(testAiReportDto);
            
            // When
            CompletableFuture<Void> future = aiScoringService.generateCreditScoreAsync(1L);
            
            // Then
            assertNotNull(future);
            assertDoesNotThrow(() -> future.get()); // Should complete without exception
        }
    }
    
    @Nested
    @DisplayName("Retrieval Tests")
    class RetrievalTests {
        
        @Test
        @DisplayName("Should retrieve existing AI report")
        void shouldRetrieveExistingReport() {
            // Given
            when(aiReportRepository.findByLoanId(1L)).thenReturn(Optional.of(testAiReport));
            when(aiReportMapper.toDto(testAiReport)).thenReturn(testAiReportDto);
            
            // When
            ApiResponse<AiReportDto> result = aiScoringService.getAiReport(1L);
            
            // Then
            assertNotNull(result);
            assertTrue(result.isSuccess());
            assertEquals(720, result.getData().getScore());
            assertEquals("LOW", result.getData().getRiskLevel());
        }
        
        @Test
        @DisplayName("Should throw exception when report not found")
        void shouldThrowExceptionWhenReportNotFound() {
            // Given
            when(aiReportRepository.findByLoanId(1L)).thenReturn(Optional.empty());
            
            // When & Then
            assertThrows(ResourceNotFoundException.class, () -> {
                aiScoringService.getAiReport(1L);
            });
        }
        
        @Test
        @DisplayName("Should retrieve reports by risk level")
        void shouldRetrieveReportsByRiskLevel() {
            // Given
            List<AiReport> reports = List.of(testAiReport);
            Page<AiReport> page = new PageImpl<>(reports);
            
            when(aiReportRepository.findByRiskLevel(AiReport.RiskLevel.LOW, null))
                    .thenReturn(page);
            when(aiReportMapper.toDto(testAiReport)).thenReturn(testAiReportDto);
            
            // When
            ApiResponse<List<AiReportDto>> result = aiScoringService.getAiReportsByRiskLevel("LOW");
            
            // Then
            assertNotNull(result);
            assertTrue(result.isSuccess());
            assertEquals(1, result.getData().size());
            assertEquals("LOW", result.getData().get(0).getRiskLevel());
        }
        
        @Test
        @DisplayName("Should retrieve AI score statistics")
        void shouldRetrieveStatistics() {
            // Given
            when(aiReportRepository.getAverageScore()).thenReturn(720.5);
            when(aiReportRepository.count()).thenReturn(100L);
            when(aiReportRepository.getRiskLevelDistribution())
                    .thenReturn(List.of(new Object[]{"LOW", 50L}, new Object[]{"MEDIUM", 30L}));
            
            // When
            ApiResponse<Map<String, Object>> result = aiScoringService.getAiScoreStatistics();
            
            // Then
            assertNotNull(result);
            assertTrue(result.isSuccess());
            assertEquals(720.5, result.getData().get("averageScore"));
            assertEquals(100L, result.getData().get("totalReports"));
            
            @SuppressWarnings("unchecked")
            Map<String, Long> distribution = (Map<String, Long>) result.getData().get("riskLevelDistribution");
            assertEquals(50L, distribution.get("LOW"));
            assertEquals(30L, distribution.get("MEDIUM"));
        }
    }
    
    @Nested
    @DisplayName("Fallback Logic Tests")
    class FallbackLogicTests {
        
        @Test
        @DisplayName("Should calculate fallback score based on loan-to-income ratio")
        void shouldCalculateFallbackScore() {
            // Test different loan-to-income scenarios
            testFallbackScenario(BigDecimal.valueOf(25000), BigDecimal.valueOf(100000), 720, AiReport.RiskLevel.LOW);
            testFallbackScenario(BigDecimal.valueOf(50000), BigDecimal.valueOf(400000), 680, AiReport.RiskLevel.MEDIUM);
            testFallbackScenario(BigDecimal.valueOf(30000), BigDecimal.valueOf(500000), 580, AiReport.RiskLevel.HIGH);
        }
        
        private void testFallbackScenario(BigDecimal income, BigDecimal loanAmount, int expectedScore, AiReport.RiskLevel expectedRisk) {
            // Setup loan with specific income/amount
            Loan testScenarioLoan = Loan.builder()
                    .id(2L)
                    .monthlyIncome(income)
                    .amount(loanAmount)
                    .monthlyEmi(BigDecimal.valueOf(4000))
                    .user(testUser)
                    .type(Loan.LoanType.PERSONAL)
                    .durationMonths(12)
                    .build();
            
            when(loanRepository.findById(2L)).thenReturn(Optional.of(testScenarioLoan));
            when(aiReportRepository.findByLoanId(2L)).thenReturn(Optional.empty());
            when(geminiConfig.isConfigured()).thenReturn(false);
            
            when(aiReportRepository.save(any(AiReport.class))).thenAnswer(invocation -> {
                AiReport report = invocation.getArgument(0);
                assertEquals(expectedScore, report.getScore());
                assertEquals(expectedRisk, report.getRiskLevel());
                return report;
            });
            
            when(aiReportMapper.toDto(any())).thenReturn(
                AiReportDto.builder().score(expectedScore).riskLevel(expectedRisk.name()).build()
            );
            
            // Test the scenario
            ApiResponse<AiReportDto> result = aiScoringService.generateCreditScore(2L);
            
            assertTrue(result.isSuccess());
            assertEquals(expectedScore, result.getData().getScore());
            assertEquals(expectedRisk.name(), result.getData().getRiskLevel());
        }
    }
    
    // Helper methods for setting up mocks
    private void setupSuccessfulGeminiCall() throws Exception {
        String successResponse = """
            {
                "candidates": [{
                    "content": {
                        "parts": [{
                            "text": "{\\"score\\": 720, \\"riskLevel\\": \\"LOW\\", \\"recommendation\\": \\"Excellent credit profile\\", \\"factors\\": [\\"STABLE_INCOME\\", \\"LOW_DTI_RATIO\\"]}"
                        }]
                    },
                    "finishReason": "STOP"
                }]
            }
            """;
        
        setupGeminiCallWithResponse(successResponse);
    }
    
    private void setupFailedGeminiCall() {
        when(geminiWebClient.post()).thenReturn(requestBodyUriSpec);
        when(requestBodyUriSpec.uri(any(java.util.function.Function.class))).thenReturn(requestBodySpec);
        when(requestBodySpec.bodyValue(any())).thenReturn(requestBodySpec);
        when(requestBodySpec.retrieve()).thenReturn(responseSpec);
        when(responseSpec.bodyToMono(String.class))
                .thenReturn(Mono.error(new WebClientResponseException(500, "Internal Server Error", null, null, null)));
    }
    
    private void setupGeminiCallWithResponse(String response) {
        when(geminiWebClient.post()).thenReturn(requestBodyUriSpec);
        when(requestBodyUriSpec.uri(any(java.util.function.Function.class))).thenReturn(requestBodySpec);
        when(requestBodySpec.bodyValue(any())).thenReturn(requestBodySpec);
        when(requestBodySpec.retrieve()).thenReturn(responseSpec);
        when(responseSpec.bodyToMono(String.class)).thenReturn(Mono.just(response));
    }
}