package com.fintech.loanapp.performance;

import com.fintech.loanapp.dto.response.AiReportDto;
import com.fintech.loanapp.dto.response.ApiResponse;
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

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named = "GEMINI_API_KEY", matches = ".+")
@EnabledIfEnvironmentVariable(named = "RUN_PERFORMANCE_TESTS", matches = "true")
@DisplayName("Gemini AI Performance Tests")
public class GeminiPerformanceTest {
    
    @Autowired
    private AiScoringService aiScoringService;
    
    @Autowired
    private LoanRepository loanRepository;
    
    @Autowired
    private UserRepository userRepository;
    
    @Autowired
    private AiReportRepository aiReportRepository;
    
    private User testUser;
    
    @BeforeEach
    void setUp() {
        // Clean up
        aiReportRepository.deleteAll();
        loanRepository.deleteAll();
        userRepository.deleteAll();
        
        testUser = User.builder()
                .fullName("Performance Test User")
                .email("performance@test.com")
                .passwordHash("hashedpassword")
                .phone("9999999999")
                .dateOfBirth(LocalDateTime.now().minusYears(30))
                .panNumber("PERF1234T")
                .aadharNumber("999999999999")
                .kycUrl("http://example.com/perf-kyc.pdf")
                .role(User.UserRole.CUSTOMER)
                .status(User.UserStatus.ACTIVE)
                .build();
        
        testUser = userRepository.save(testUser);
    }
    
    @Test
    @DisplayName("Should handle sequential requests within acceptable time")
    void shouldHandleSequentialRequestsWithinTime() {
        int numberOfRequests = 5;
        List<Long> responseTimes = new ArrayList<>();
        List<Loan> testLoans = createTestLoans(numberOfRequests);
        
        System.out.println("=== Sequential Performance Test ===");
        System.out.println("Running " + numberOfRequests + " sequential requests...");
        
        Instant startTime = Instant.now();
        
        for (int i = 0; i < numberOfRequests; i++) {
            Instant requestStart = Instant.now();
            
            ApiResponse<AiReportDto> response = aiScoringService.generateCreditScore(testLoans.get(i).getId());
            
            Instant requestEnd = Instant.now();
            long responseTime = Duration.between(requestStart, requestEnd).toMillis();
            responseTimes.add(responseTime);
            
            assertTrue(response.isSuccess(), "Request " + (i + 1) + " should succeed");
            assertNotNull(response.getData());
            
            System.out.println("Request " + (i + 1) + ": " + responseTime + "ms - Score: " + response.getData().getScore());
            
            // Add delay to be respectful to API rate limits
            try {
                Thread.sleep(2000); // 2 seconds between requests
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        
        Instant endTime = Instant.now();
        long totalTime = Duration.between(startTime, endTime).toMillis();
        
        // Calculate statistics
        double averageResponseTime = responseTimes.stream().mapToLong(Long::longValue).average().orElse(0);
        long maxResponseTime = Collections.max(responseTimes);
        long minResponseTime = Collections.min(responseTimes);
        
        System.out.println("=== Sequential Test Results ===");
        System.out.println("Total Time: " + totalTime + "ms");
        System.out.println("Average Response Time: " + String.format("%.2f", averageResponseTime) + "ms");
        System.out.println("Min Response Time: " + minResponseTime + "ms");
        System.out.println("Max Response Time: " + maxResponseTime + "ms");
        System.out.println("===============================");
        
        // Assertions
        assertTrue(averageResponseTime < 15000, // 15 seconds average
                   "Average response time should be under 15 seconds, got: " + averageResponseTime + "ms");
        assertTrue(maxResponseTime < 30000, // 30 seconds max
                   "Max response time should be under 30 seconds, got: " + maxResponseTime + "ms");
    }
    
    @Test
    @DisplayName("Should handle concurrent requests efficiently")
    void shouldHandleConcurrentRequestsEfficiently() throws InterruptedException, ExecutionException {
        int numberOfRequests = 3; // Limited for API rate limiting
        List<Loan> testLoans = createTestLoans(numberOfRequests);
        List<CompletableFuture<Long>> futures = new ArrayList<>();
        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger failCount = new AtomicInteger(0);
        
        System.out.println("=== Concurrent Performance Test ===");
        System.out.println("Running " + numberOfRequests + " concurrent requests...");
        
        Instant startTime = Instant.now();
        
        // Start all requests concurrently
        for (int i = 0; i < numberOfRequests; i++) {
            final int requestIndex = i;
            final Long loanId = testLoans.get(i).getId();
            
            CompletableFuture<Long> future = CompletableFuture.supplyAsync(() -> {
                try {
                    Instant requestStart = Instant.now();
                    
                    ApiResponse<AiReportDto> response = aiScoringService.generateCreditScore(loanId);
                    
                    Instant requestEnd = Instant.now();
                    long responseTime = Duration.between(requestStart, requestEnd).toMillis();
                    
                    if (response.isSuccess()) {
                        successCount.incrementAndGet();
                        System.out.println("Concurrent Request " + (requestIndex + 1) + " SUCCESS: " + 
                                         responseTime + "ms - Score: " + response.getData().getScore());
                    } else {
                        failCount.incrementAndGet();
                        System.out.println("Concurrent Request " + (requestIndex + 1) + " FAILED: " + 
                                         response.getMessage());
                    }
                    
                    return responseTime;
                } catch (Exception e) {
                    failCount.incrementAndGet();
                    System.out.println("Concurrent Request " + (requestIndex + 1) + " ERROR: " + e.getMessage());
                    return -1L;
                }
            });
            
            futures.add(future);
        }
        
        // Wait for all requests to complete
        List<Long> responseTimes = new ArrayList<>();
        for (CompletableFuture<Long> future : futures) {
            Long responseTime = future.get(60, TimeUnit.SECONDS); // 60 second timeout
            if (responseTime > 0) {
                responseTimes.add(responseTime);
            }
        }
        
        Instant endTime = Instant.now();
        long totalTime = Duration.between(startTime, endTime).toMillis();
        
        System.out.println("=== Concurrent Test Results ===");
        System.out.println("Total Time: " + totalTime + "ms");
        System.out.println("Successful Requests: " + successCount.get());
        System.out.println("Failed Requests: " + failCount.get());
        
        if (!responseTimes.isEmpty()) {
            double averageResponseTime = responseTimes.stream().mapToLong(Long::longValue).average().orElse(0);
            System.out.println("Average Response Time: " + String.format("%.2f", averageResponseTime) + "ms");
        }
        System.out.println("==============================");
        
        // Assertions - Allow some failures due to rate limiting
        assertTrue(successCount.get() >= numberOfRequests / 2, 
                   "At least half of concurrent requests should succeed");
    }
    
    @Test
    @DisplayName("Should maintain performance under different loan scenarios")
    void shouldMaintainPerformanceUnderDifferentScenarios() {
        List<TestScenario> scenarios = createTestScenarios();
        
        System.out.println("=== Scenario Performance Test ===");
        
        for (TestScenario scenario : scenarios) {
            Loan testLoan = createLoanForScenario(scenario);
            
            Instant startTime = Instant.now();
            ApiResponse<AiReportDto> response = aiScoringService.generateCreditScore(testLoan.getId());
            Instant endTime = Instant.now();
            
            long responseTime = Duration.between(startTime, endTime).toMillis();
            
            assertTrue(response.isSuccess(), "Scenario '" + scenario.getName() + "' should succeed");
            assertNotNull(response.getData());
            
            System.out.println("Scenario: " + scenario.getName());
            System.out.println("  Response Time: " + responseTime + "ms");
            System.out.println("  Score: " + response.getData().getScore());
            System.out.println("  Risk: " + response.getData().getRiskLevel());
            
            // Performance assertion - complex scenarios shouldn't take too long
            assertTrue(responseTime < 20000, 
                       "Scenario '" + scenario.getName() + "' took too long: " + responseTime + "ms");
            
            // Small delay between scenarios
            try {
                Thread.sleep(1500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        
        System.out.println("================================");
    }
    
    @Test
    @DisplayName("Should handle timeout scenarios gracefully")
    void shouldHandleTimeoutScenariosGracefully() {
        // This test is more about ensuring the system doesn't hang indefinitely
        Loan testLoan = Loan.builder()
                .user(testUser)
                .type(Loan.LoanType.BUSINESS)
                .amount(BigDecimal.valueOf(1000000))
                .durationMonths(60)
                .monthlyIncome(BigDecimal.valueOf(100000))
                .monthlyEmi(BigDecimal.valueOf(20000))
                .status(Loan.LoanStatus.PENDING)
                .purpose("Complex business expansion with multiple risk factors that might cause longer AI processing time")
                .employmentDetails("Complex employment situation with multiple income sources, variable income, and recent job changes that require detailed analysis")
                .build();
        
        testLoan = loanRepository.save(testLoan);
        
        Instant startTime = Instant.now();
        
        // Use CompletableFuture with timeout to test timeout handling
        CompletableFuture<ApiResponse<AiReportDto>> future = CompletableFuture.supplyAsync(() -> 
            aiScoringService.generateCreditScore(testLoan.getId())
        );
        
        try {
            ApiResponse<AiReportDto> response = future.get(45, TimeUnit.SECONDS); // 45 second timeout
            Instant endTime = Instant.now();
            long responseTime = Duration.between(startTime, endTime).toMillis();
            
            assertTrue(response.isSuccess(), "Complex scenario should eventually succeed or fall back");
            assertNotNull(response.getData());
            
            System.out.println("=== Timeout Test Results ===");
            System.out.println("Response Time: " + responseTime + "ms");
            System.out.println("Score: " + response.getData().getScore());
            System.out.println("Model: " + response.getData().getModelVersion());
            System.out.println("============================");
            
        } catch (java.util.concurrent.TimeoutException e) {
            fail("Request should not timeout - system should use fallback logic");
        } catch (Exception e) {
            fail("Request should not fail with exception: " + e.getMessage());
        }
    }
    
    private List<Loan> createTestLoans(int count) {
        List<Loan> loans = new ArrayList<>();
        
        for (int i = 0; i < count; i++) {
            Loan loan = Loan.builder()
                    .user(testUser)
                    .type(Loan.LoanType.PERSONAL)
                    .amount(BigDecimal.valueOf(50000 + (i * 25000)))
                    .durationMonths(12 + (i * 6))
                    .monthlyIncome(BigDecimal.valueOf(40000 + (i * 10000)))
                    .monthlyEmi(BigDecimal.valueOf(4000 + (i * 1000)))
                    .status(Loan.LoanStatus.PENDING)
                    .purpose("Performance test loan " + (i + 1))
                    .employmentDetails("Test employment details for loan " + (i + 1))
                    .build();
            
            loans.add(loanRepository.save(loan));
        }
        
        return loans;
    }
    
    private List<TestScenario> createTestScenarios() {
        List<TestScenario> scenarios = new ArrayList<>();
        
        scenarios.add(new TestScenario("Simple Personal Loan", 
                Loan.LoanType.PERSONAL, 
                BigDecimal.valueOf(50000), 
                BigDecimal.valueOf(60000),
                "Simple personal loan for home improvement"));
        
        scenarios.add(new TestScenario("Complex Business Loan", 
                Loan.LoanType.BUSINESS, 
                BigDecimal.valueOf(500000), 
                BigDecimal.valueOf(80000),
                "Complex business expansion with detailed financial projections and market analysis"));
        
        scenarios.add(new TestScenario("High-Value Car Loan", 
                Loan.LoanType.CAR, 
                BigDecimal.valueOf(800000), 
                BigDecimal.valueOf(120000),
                "Premium luxury vehicle purchase with extended warranty and insurance"));
        
        return scenarios;
    }
    
    private Loan createLoanForScenario(TestScenario scenario) {
        Loan loan = Loan.builder()
                .user(testUser)
                .type(scenario.getLoanType())
                .amount(scenario.getAmount())
                .durationMonths(24)
                .monthlyIncome(scenario.getMonthlyIncome())
                .monthlyEmi(scenario.getAmount().divide(BigDecimal.valueOf(24), 2, BigDecimal.ROUND_HALF_UP))
                .status(Loan.LoanStatus.PENDING)
                .purpose(scenario.getDescription())
                .employmentDetails("Employment details for " + scenario.getName())
                .build();
        
        return loanRepository.save(loan);
    }
    
    private static class TestScenario {
        private final String name;
        private final Loan.LoanType loanType;
        private final BigDecimal amount;
        private final BigDecimal monthlyIncome;
        private final String description;
        
        public TestScenario(String name, Loan.LoanType loanType, BigDecimal amount, 
                           BigDecimal monthlyIncome, String description) {
            this.name = name;
            this.loanType = loanType;
            this.amount = amount;
            this.monthlyIncome = monthlyIncome;
            this.description = description;
        }
        
        public String getName() { return name; }
        public Loan.LoanType getLoanType() { return loanType; }
        public BigDecimal getAmount() { return amount; }
        public BigDecimal getMonthlyIncome() { return monthlyIncome; }
        public String getDescription() { return description; }
    }
}