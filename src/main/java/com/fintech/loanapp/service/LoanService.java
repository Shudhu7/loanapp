package com.fintech.loanapp.service;

import com.fintech.loanapp.dto.request.LoanApplicationRequest;
import com.fintech.loanapp.dto.request.LoanApprovalRequest;
import com.fintech.loanapp.dto.response.ApiResponse;
import com.fintech.loanapp.dto.response.LoanDto;
import com.fintech.loanapp.entity.Loan;
import com.fintech.loanapp.entity.Payment;
import com.fintech.loanapp.entity.User;
import com.fintech.loanapp.exception.BadRequestException;
import com.fintech.loanapp.exception.ResourceNotFoundException;
import com.fintech.loanapp.exception.UnauthorizedException;
import com.fintech.loanapp.mapper.LoanMapper;
import com.fintech.loanapp.repository.LoanRepository;
import com.fintech.loanapp.repository.PaymentRepository;
import com.fintech.loanapp.repository.UserRepository;
import com.fintech.loanapp.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class LoanService {
    
    private final LoanRepository loanRepository;
    private final UserRepository userRepository;
    private final PaymentRepository paymentRepository;
    private final LoanMapper loanMapper;
    private final FileStorageService fileStorageService;
    private final NotificationService notificationService;
    private final AiScoringService aiScoringService;
    
    @Value("${app.default.interest-rate:12.5}")
    private Double defaultInterestRate;
    
    @Transactional
    public ApiResponse<LoanDto> applyForLoan(LoanApplicationRequest request, List<MultipartFile> documents) {
        log.info("Processing loan application for amount: {}", request.getAmount());
        
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        UserPrincipal userPrincipal = (UserPrincipal) authentication.getPrincipal();
        
        User user = userRepository.findById(userPrincipal.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        
        // Check if user has KYC verified
        if (user.getStatus() != User.UserStatus.ACTIVE) {
            throw new BadRequestException("Please complete your KYC verification before applying for a loan");
        }
        
        // Check for existing pending/approved loans
        List<Loan> existingLoans = loanRepository.findByUserIdAndStatus(user.getId(), Loan.LoanStatus.PENDING);
        existingLoans.addAll(loanRepository.findByUserIdAndStatus(user.getId(), Loan.LoanStatus.APPROVED));
        existingLoans.addAll(loanRepository.findByUserIdAndStatus(user.getId(), Loan.LoanStatus.DISBURSED));
        
        if (!existingLoans.isEmpty()) {
            throw new BadRequestException("You already have an active or pending loan application");
        }
        
        // Calculate EMI and total amount
        BigDecimal interestRate = BigDecimal.valueOf(defaultInterestRate);
        BigDecimal monthlyEmi = calculateEMI(request.getAmount(), interestRate, request.getDurationMonths());
        BigDecimal totalAmount = monthlyEmi.multiply(BigDecimal.valueOf(request.getDurationMonths()));
        
        // Create loan entity
        Loan loan = Loan.builder()
                .user(user)
                .type(request.getType())
                .amount(request.getAmount())
                .durationMonths(request.getDurationMonths())
                .interestRate(interestRate)
                .monthlyEmi(monthlyEmi)
                .totalAmount(totalAmount)
                .status(Loan.LoanStatus.PENDING)
                .purpose(request.getPurpose())
                .employmentDetails(request.getEmploymentDetails())
                .monthlyIncome(request.getMonthlyIncome())
                .build();
        
        loan = loanRepository.save(loan);
        
        // Upload KYC documents if provided
        if (documents != null && !documents.isEmpty()) {
            try {
                List<String> documentUrls = new ArrayList<>();
                for (MultipartFile document : documents) {
                    String documentUrl = fileStorageService.uploadFile(document, "kyc/" + user.getId());
                    documentUrls.add(documentUrl);
                }
                
                // Store document URLs in user's KYC field (you might want a separate documents table)
                user.setKycUrl(String.join(",", documentUrls));
                userRepository.save(user);
                
            } catch (Exception e) {
                log.error("Error uploading documents for loan: {}", loan.getId(), e);
                throw new BadRequestException("Error uploading documents. Please try again.");
            }
        }
        
        // Send notification
        notificationService.sendLoanApplicationNotification(user, loan);
        
        LoanDto loanDto = loanMapper.toDto(loan);
        
        log.info("Loan application created successfully with ID: {}", loan.getId());
        
        return ApiResponse.success("Loan application submitted successfully", loanDto);
    }
    
    @Transactional(readOnly = true)
    public ApiResponse<LoanDto> getLoanById(Long loanId) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        UserPrincipal userPrincipal = (UserPrincipal) authentication.getPrincipal();
        
        Loan loan;
        
        // If user is CUSTOMER, they can only view their own loans
        if (userPrincipal.getRole() == User.UserRole.CUSTOMER) {
            loan = loanRepository.findByIdAndUserId(loanId, userPrincipal.getId())
                    .orElseThrow(() -> new ResourceNotFoundException("Loan not found"));
        } else {
            // LOAN_OFFICER and ADMIN can view any loan
            loan = loanRepository.findById(loanId)
                    .orElseThrow(() -> new ResourceNotFoundException("Loan not found"));
        }
        
        LoanDto loanDto = loanMapper.toDto(loan);
        
        return ApiResponse.success(loanDto);
    }
    
    @Transactional(readOnly = true)
    public ApiResponse<Page<LoanDto>> getUserLoans(Long userId, int page, int size) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        UserPrincipal userPrincipal = (UserPrincipal) authentication.getPrincipal();
        
        // Customers can only view their own loans
        if (userPrincipal.getRole() == User.UserRole.CUSTOMER && !userPrincipal.getId().equals(userId)) {
            throw new UnauthorizedException("You can only view your own loans");
        }
        
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<Loan> loansPage = loanRepository.findByUserId(userId, pageable);
        Page<LoanDto> loanDtosPage = loansPage.map(loanMapper::toDto);
        
        return ApiResponse.success(loanDtosPage);
    }
    
    @Transactional(readOnly = true)
    public ApiResponse<Page<LoanDto>> getAllLoans(int page, int size, String status, String type) {
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        
        Loan.LoanStatus loanStatus = status != null ? Loan.LoanStatus.valueOf(status.toUpperCase()) : null;
        Loan.LoanType loanType = type != null ? Loan.LoanType.valueOf(type.toUpperCase()) : null;
        
        Page<Loan> loansPage = loanRepository.findWithFilters(null, loanStatus, loanType, pageable);
        Page<LoanDto> loanDtosPage = loansPage.map(loanMapper::toDto);
        
        return ApiResponse.success(loanDtosPage);
    }
    
    @Transactional(readOnly = true)
    public ApiResponse<Page<LoanDto>> getPendingLoans(int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "createdAt"));
        Page<Loan> loansPage = loanRepository.findByStatus(Loan.LoanStatus.PENDING, pageable);
        Page<LoanDto> loanDtosPage = loansPage.map(loanMapper::toDto);
        
        return ApiResponse.success(loanDtosPage);
    }
    
    @Transactional
    public ApiResponse<LoanDto> approveLoan(Long loanId, LoanApprovalRequest request) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        UserPrincipal userPrincipal = (UserPrincipal) authentication.getPrincipal();
        
        Loan loan = loanRepository.findById(loanId)
                .orElseThrow(() -> new ResourceNotFoundException("Loan not found"));
        
        if (loan.getStatus() != Loan.LoanStatus.PENDING && loan.getStatus() != Loan.LoanStatus.VERIFIED) {
            throw new BadRequestException("Loan is not in a state that can be approved/rejected");
        }
        
        if (request.getApproved()) {
            // Approve loan
            loan.setStatus(Loan.LoanStatus.APPROVED);
            loan.setApprovedBy(userPrincipal.getId());
            loan.setApprovedAt(LocalDateTime.now());
            
            // Update loan details if provided
            if (request.getApprovedAmount() != null) {
                loan.setAmount(request.getApprovedAmount());
                // Recalculate EMI and total amount
                BigDecimal interestRate = request.getInterestRate() != null ? 
                    request.getInterestRate() : loan.getInterestRate();
                loan.setInterestRate(interestRate);
                
                BigDecimal monthlyEmi = calculateEMI(loan.getAmount(), interestRate, loan.getDurationMonths());
                loan.setMonthlyEmi(monthlyEmi);
                loan.setTotalAmount(monthlyEmi.multiply(BigDecimal.valueOf(loan.getDurationMonths())));
            }
            
            loan = loanRepository.save(loan);
            
            // Generate EMI schedule
            generateEMISchedule(loan);
            
            // Request AI credit scoring
            try {
                aiScoringService.generateCreditScore(loan.getId());
            } catch (Exception e) {
                log.error("Failed to generate AI credit score for loan: {}", loanId, e);
            }
            
            // Send approval notification
            notificationService.sendLoanApprovalNotification(loan.getUser(), loan);
            
        } else {
            // Reject loan
            loan.setStatus(Loan.LoanStatus.REJECTED);
            loan.setRejectionReason(request.getRejectionReason());
            loan.setApprovedBy(userPrincipal.getId());
            loan.setApprovedAt(LocalDateTime.now());
            
            loan = loanRepository.save(loan);
            
            // Send rejection notification
            notificationService.sendLoanRejectionNotification(loan.getUser(), loan);
        }
        
        LoanDto loanDto = loanMapper.toDto(loan);
        
        log.info("Loan {} {} by user: {}", loanId, request.getApproved() ? "approved" : "rejected", userPrincipal.getId());
        
        return ApiResponse.success("Loan " + (request.getApproved() ? "approved" : "rejected") + " successfully", loanDto);
    }
    
    @Transactional
    public ApiResponse<String> disburseLoan(Long loanId) {
        Loan loan = loanRepository.findById(loanId)
                .orElseThrow(() -> new ResourceNotFoundException("Loan not found"));
        
        if (loan.getStatus() != Loan.LoanStatus.APPROVED) {
            throw new BadRequestException("Loan must be approved before disbursement");
        }
        
        // In a real application, you would integrate with payment gateway for disbursement
        loan.setStatus(Loan.LoanStatus.DISBURSED);
        loan.setDisbursedAt(LocalDateTime.now());
        
        loanRepository.save(loan);
        
        // Send disbursement notification
        notificationService.sendLoanDisbursementNotification(loan.getUser(), loan);
        
        log.info("Loan {} disbursed successfully", loanId);
        
        return ApiResponse.success("Loan disbursed successfully");
    }
    
    private BigDecimal calculateEMI(BigDecimal principal, BigDecimal annualRate, Integer durationMonths) {
        if (annualRate.compareTo(BigDecimal.ZERO) == 0) {
            return principal.divide(BigDecimal.valueOf(durationMonths), 2, RoundingMode.HALF_UP);
        }
        
        BigDecimal monthlyRate = annualRate.divide(BigDecimal.valueOf(1200), 10, RoundingMode.HALF_UP); // Annual to monthly
        BigDecimal onePlusR = BigDecimal.ONE.add(monthlyRate);
        BigDecimal onePlusRPowN = onePlusR.pow(durationMonths, MathContext.DECIMAL128);
        
        BigDecimal numerator = principal.multiply(monthlyRate).multiply(onePlusRPowN);
        BigDecimal denominator = onePlusRPowN.subtract(BigDecimal.ONE);
        
        return numerator.divide(denominator, 2, RoundingMode.HALF_UP);
    }
    
    @Transactional
    protected void generateEMISchedule(Loan loan) {
        List<Payment> payments = new ArrayList<>();
        BigDecimal remainingPrincipal = loan.getAmount();
        BigDecimal monthlyRate = loan.getInterestRate().divide(BigDecimal.valueOf(1200), 10, RoundingMode.HALF_UP);
        LocalDate dueDate = LocalDate.now().plusMonths(1);
        
        for (int i = 1; i <= loan.getDurationMonths(); i++) {
            BigDecimal interestAmount = remainingPrincipal.multiply(monthlyRate).setScale(2, RoundingMode.HALF_UP);
            BigDecimal principalAmount = loan.getMonthlyEmi().subtract(interestAmount);
            
            // Adjust for last EMI to handle rounding differences
            if (i == loan.getDurationMonths()) {
                principalAmount = remainingPrincipal;
                interestAmount = loan.getMonthlyEmi().subtract(principalAmount);
            }
            
            Payment payment = Payment.builder()
                    .loan(loan)
                    .emiNumber(i)
                    .dueDate(dueDate)
                    .amount(loan.getMonthlyEmi())
                    .principalAmount(principalAmount)
                    .interestAmount(interestAmount)
                    .status(Payment.PaymentStatus.PENDING)
                    .build();
            
            payments.add(payment);
            
            remainingPrincipal = remainingPrincipal.subtract(principalAmount);
            dueDate = dueDate.plusMonths(1);
        }
        
        paymentRepository.saveAll(payments);
        
        log.info("Generated {} EMI payments for loan: {}", payments.size(), loan.getId());
    }
    
    @Transactional(readOnly = true)
    public ApiResponse<List<LoanDto>> getLoansByDateRange(LocalDateTime startDate, LocalDateTime endDate) {
        List<Loan> loans = loanRepository.findByCreatedAtBetween(startDate, endDate);
        List<LoanDto> loanDtos = loans.stream()
                .map(loanMapper::toDto)
                .toList();
        
        return ApiResponse.success(loanDtos);
    }
    
    @Transactional
    public ApiResponse<String> closeLoan(Long loanId) {
        Loan loan = loanRepository.findById(loanId)
                .orElseThrow(() -> new ResourceNotFoundException("Loan not found"));
        
        // Check if all payments are completed
        List<Payment> pendingPayments = paymentRepository.findByLoanIdOrderByEmiNumberAsc(loanId)
                .stream()
                .filter(p -> p.getStatus() == Payment.PaymentStatus.PENDING || p.getStatus() == Payment.PaymentStatus.OVERDUE)
                .toList();
        
        if (!pendingPayments.isEmpty()) {
            throw new BadRequestException("Cannot close loan with pending payments");
        }
        
        loan.setStatus(Loan.LoanStatus.CLOSED);
        loanRepository.save(loan);
        
        // Send loan closure notification
        notificationService.sendLoanClosureNotification(loan.getUser(), loan);
        
        log.info("Loan {} closed successfully", loanId);
        
        return ApiResponse.success("Loan closed successfully");
    }
}