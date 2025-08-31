package com.fintech.loanapp.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fintech.loanapp.dto.request.LoanApplicationRequest;
import com.fintech.loanapp.entity.Loan;
import com.fintech.loanapp.entity.User;
import com.fintech.loanapp.repository.LoanRepository;
import com.fintech.loanapp.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureWebMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebMvc
@ActiveProfiles("test")
@Testcontainers
@Transactional
public class LoanApplicationIntegrationTest {
    
    @Container
    static MySQLContainer<?> mysql = new MySQLContainer<>("mysql:8.0")
            .withDatabaseName("loanapp_test")
            .withUsername("test")
            .withPassword("test");
    
    @Autowired
    private MockMvc mockMvc;
    
    @Autowired
    private ObjectMapper objectMapper;
    
    @Autowired
    private UserRepository userRepository;
    
    @Autowired
    private LoanRepository loanRepository;
    
    @Autowired
    private PasswordEncoder passwordEncoder;
    
    private User testUser;
    
    @BeforeEach
    void setUp() {
        testUser = User.builder()
                .fullName("Test User")
                .email("test@example.com")
                .passwordHash(passwordEncoder.encode("password"))
                .phone("1234567890")
                .role(User.UserRole.CUSTOMER)
                .status(User.UserStatus.ACTIVE)
                .build();
        
        userRepository.save(testUser);
    }
    
    @Test
    @WithMockUser(username = "test@example.com", roles = "CUSTOMER")
    void applyForLoan_Success() throws Exception {
        // Given
        LoanApplicationRequest request = new LoanApplicationRequest();
        request.setType(Loan.LoanType.PERSONAL);
        request.setAmount(BigDecimal.valueOf(50000));
        request.setDurationMonths(12);
        request.setPurpose("Home renovation");
        request.setEmploymentDetails("Software Engineer");
        request.setMonthlyIncome(BigDecimal.valueOf(80000));
        
        // When & Then
        mockMvc.perform(post("/api/loans/apply")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("Loan application submitted successfully"))
                .andExpect(jsonPath("$.data.type").value("PERSONAL"))
                .andExpect(jsonPath("$.data.amount").value(50000));
    }
    
    @Test
    @WithMockUser(username = "test@example.com", roles = "CUSTOMER")
    void applyForLoan_InvalidData() throws Exception {
        // Given - Invalid request with missing required fields
        LoanApplicationRequest request = new LoanApplicationRequest();
        request.setType(Loan.LoanType.PERSONAL);
        // Missing amount and other required fields
        
        // When & Then
        mockMvc.perform(post("/api/loans/apply")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.validationErrors").exists());
    }
}
