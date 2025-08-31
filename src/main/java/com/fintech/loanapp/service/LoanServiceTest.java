package com.fintech.loanapp.service;

import com.fintech.loanapp.dto.request.LoanApplicationRequest;
import com.fintech.loanapp.dto.request.LoanApprovalRequest;
import com.fintech.loanapp.dto.response.ApiResponse;
import com.fintech.loanapp.dto.response.LoanDto;
import com.fintech.loanapp.entity.Loan;
import com.fintech.loanapp.entity.User;
import com.fintech.loanapp.exception.BadRequestException;
import com.fintech.loanapp.exception.ResourceNotFoundException;
import com.fintech.loanapp.mapper.LoanMapper;
import com.fintech.loanapp.repository.LoanRepository;
import com.fintech.loanapp.repository.PaymentRepository;
import com.fintech.loanapp.repository.UserRepository;
import com.fintech.loanapp.security.UserPrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LoanServiceTest {
    
    @Mock
    private LoanRepository loanRepository;
    
    @Mock
    private UserRepository userRepository;
    
    @Mock
    private PaymentRepository paymentRepository;
    
    @Mock
    private LoanMapper loanMapper;
    
    @Mock
    private FileStorageService fileStorageService;
    
    @Mock
    private NotificationService notificationService;
    
    @Mock
    private AiScoringService aiScoringService;
    
    @InjectMocks
    private LoanService loanService;
    
    private User testUser;
    private Loan testLoan;
    private LoanApplicationRequest loanRequest;
    private UserPrincipal userPrincipal;
    
    @BeforeEach
    void setUp() {
        testUser = User.builder()
                .id(1L)
                .fullName("Test User")
                .email("test@example.com")
                .role(User.UserRole.CUSTOMER)
                .status(User.UserStatus.ACTIVE)
                .build();
        
        testLoan = Loan.builder()
                .id(1L)
                .user(testUser)
                .type(Loan.LoanType.PERSONAL)
                .amount(BigDecimal.valueOf(50000))
                .durationMonths(12)
                .interestRate(BigDecimal.valueOf(12.5))
                .status(Loan.LoanStatus.PENDING)
                .createdAt(LocalDateTime.now())
                .build();
        
        loanRequest = new LoanApplicationRequest();
        loanRequest.setType(Loan.LoanType.PERSONAL);
        loanRequest.setAmount(BigDecimal.valueOf(50000));
        loanRequest.setDurationMonths(12);
        loanRequest.setPurpose("Home renovation");
        loanRequest.setEmploymentDetails("Software Engineer");
        loanRequest.setMonthlyIncome(BigDecimal.valueOf(80000));
        
        userPrincipal = new UserPrincipal(1L, "Test User", "test@example.com", 
            "password", User.UserRole.CUSTOMER, User.UserStatus.ACTIVE, null);
        
        // Mock Security Context
        Authentication authentication = mock(Authentication.class);
        SecurityContext securityContext = mock(SecurityContext.class);
        when(securityContext.getAuthentication()).thenReturn(authentication);
        when(authentication.getPrincipal()).thenReturn(userPrincipal);
        SecurityContextHolder.setContext(securityContext);
    }
    
    @Test
    void applyForLoan_Success() {
        // Given
        when(userRepository.findById(1L)).thenReturn(Optional.of(testUser));
        when(loanRepository.findByUserIdAndStatus(eq(1L), any())).thenReturn(new ArrayList<>());
        when(loanRepository.save(any(Loan.class))).thenReturn(testLoan);
        when(loanMapper.toDto(any(Loan.class))).thenReturn(new LoanDto());
        doNothing().when(notificationService).sendLoanApplicationNotification(any(), any());
        
        // When
        ApiResponse<LoanDto> response = loanService.applyForLoan(loanRequest, null);
        
        // Then
        assertTrue(response.isSuccess());
        assertEquals("Loan application submitted successfully", response.getMessage());
        verify(loanRepository).save(any(Loan.class));
        verify(notificationService).sendLoanApplicationNotification(testUser, testLoan);
    }
    
    @Test
    void applyForLoan_UserNotActive() {
        // Given
        testUser.setStatus(User.UserStatus.UNVERIFIED);
        when(userRepository.findById(1L)).thenReturn(Optional.of(testUser));
        
        // When & Then
        BadRequestException exception = assertThrows(BadRequestException.class,
            () -> loanService.applyForLoan(loanRequest, null));
        
        assertEquals("Please complete your KYC verification before applying for a loan", 
            exception.getMessage());
    }
    
    @Test
    void applyForLoan_ExistingActiveLoan() {
        // Given
        when(userRepository.findById(1L)).thenReturn(Optional.of(testUser));
        when(loanRepository.findByUserIdAndStatus(eq(1L), eq(Loan.LoanStatus.PENDING)))
            .thenReturn(List.of(testLoan));
        
        // When & Then
        BadRequestException exception = assertThrows(BadRequestException.class,
            () -> loanService.applyForLoan(loanRequest, null));
        
        assertEquals("You already have an active or pending loan application", 
            exception.getMessage());
    }
    
    @Test
    void getLoanById_Success_Customer() {
        // Given
        when(loanRepository.findByIdAndUserId(1L, 1L)).thenReturn(Optional.of(testLoan));
        when(loanMapper.toDto(testLoan)).thenReturn(new LoanDto());
        
        // When
        ApiResponse<LoanDto> response = loanService.getLoanById(1L);
        
        // Then
        assertTrue(response.isSuccess());
        verify(loanRepository).findByIdAndUserId(1L, 1L);
    }
    
    @Test
    void getLoanById_NotFound() {
        // Given
        when(loanRepository.findByIdAndUserId(1L, 1L)).thenReturn(Optional.empty());
        
        // When & Then
        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class,
            () -> loanService.getLoanById(1L));
        
        assertEquals("Loan not found", exception.getMessage());
    }
    
    @Test
    void approveLoan_Success() {
        // Given
        userPrincipal = new UserPrincipal(2L, "Loan Officer", "officer@example.com", 
            "password", User.UserRole.LOAN_OFFICER, User.UserStatus.ACTIVE, null);
        
        Authentication authentication = mock(Authentication.class);
        SecurityContext securityContext = mock(SecurityContext.class);
        when(securityContext.getAuthentication()).thenReturn(authentication);
        when(authentication.getPrincipal()).thenReturn(userPrincipal);
        SecurityContextHolder.setContext(securityContext);
        
        LoanApprovalRequest approvalRequest = new LoanApprovalRequest();
        approvalRequest.setApproved(true);
        approvalRequest.setApprovedAmount(BigDecimal.valueOf(45000));
        
        when(loanRepository.findById(1L)).thenReturn(Optional.of(testLoan));
        when(loanRepository.save(any(Loan.class))).thenReturn(testLoan);
        when(loanMapper.toDto(any(Loan.class))).thenReturn(new LoanDto());
        when(paymentRepository.saveAll(anyList())).thenReturn(new ArrayList<>());
        doNothing().when(notificationService).sendLoanApprovalNotification(any(), any());
        
        // When
        ApiResponse<LoanDto> response = loanService.approveLoan(1L, approvalRequest);
        
        // Then
        assertTrue(response.isSuccess());
        assertEquals("Loan approved successfully", response.getMessage());
        assertEquals(Loan.LoanStatus.APPROVED, testLoan.getStatus());
        assertNotNull(testLoan.getApprovedAt());
        assertEquals(Long.valueOf(2L), testLoan.getApprovedBy());
    }
    
    @Test
    void approveLoan_Reject() {
        // Given
        userPrincipal = new UserPrincipal(2L, "Loan Officer", "officer@example.com", 
            "password", User.UserRole.LOAN_OFFICER, User.UserStatus.ACTIVE, null);
        
        Authentication authentication = mock(Authentication.class);
        SecurityContext securityContext = mock(SecurityContext.class);
        when(securityContext.getAuthentication()).thenReturn(authentication);
        when(authentication.getPrincipal()).thenReturn(userPrincipal);
        SecurityContextHolder.setContext(securityContext);
        
        LoanApprovalRequest approvalRequest = new LoanApprovalRequest();
        approvalRequest.setApproved(false);
        approvalRequest.setRejectionReason("Insufficient income");
        
        when(loanRepository.findById(1L)).thenReturn(Optional.of(testLoan));
        when(loanRepository.save(any(Loan.class))).thenReturn(testLoan);
        when(loanMapper.toDto(any(Loan.class))).thenReturn(new LoanDto());
        doNothing().when(notificationService).sendLoanRejectionNotification(any(), any());
        
        // When
        ApiResponse<LoanDto> response = loanService.approveLoan(1L, approvalRequest);
        
        // Then
        assertTrue(response.isSuccess());
        assertEquals("Loan rejected successfully", response.getMessage());
        assertEquals(Loan.LoanStatus.REJECTED, testLoan.getStatus());
        assertEquals("Insufficient income", testLoan.getRejectionReason());
    }
    
    @Test
    void approveLoan_InvalidStatus() {
        // Given
        testLoan.setStatus(Loan.LoanStatus.APPROVED);
        LoanApprovalRequest approvalRequest = new LoanApprovalRequest();
        approvalRequest.setApproved(true);
        
        when(loanRepository.findById(1L)).thenReturn(Optional.of(testLoan));
        
        // When & Then
        BadRequestException exception = assertThrows(BadRequestException.class,
            () -> loanService.approveLoan(1L, approvalRequest));
        
        assertEquals("Loan is not in a state that can be approved/rejected", 
            exception.getMessage());
    }
}
