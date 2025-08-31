package com.fintech.loanapp.service;

import com.fintech.loanapp.dto.request.PaymentRequest;
import com.fintech.loanapp.dto.response.ApiResponse;
import com.fintech.loanapp.dto.response.PaymentDto;
import com.fintech.loanapp.entity.Loan;
import com.fintech.loanapp.entity.Payment;
import com.fintech.loanapp.entity.User;
import com.fintech.loanapp.exception.BadRequestException;
import com.fintech.loanapp.exception.ResourceNotFoundException;
import com.fintech.loanapp.mapper.PaymentMapper;
import com.fintech.loanapp.repository.LoanRepository;
import com.fintech.loanapp.repository.PaymentRepository;
import com.fintech.loanapp.security.UserPrincipal;
import com.stripe.Stripe;
import com.stripe.exception.StripeException;
import com.stripe.model.PaymentIntent;
import com.stripe.param.PaymentIntentCreateParams;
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

import javax.annotation.PostConstruct;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentService {
    
    private final PaymentRepository paymentRepository;
    private final LoanRepository loanRepository;
    private final PaymentMapper paymentMapper;
    private final NotificationService notificationService;
    
    @Value("${stripe.api.key}")
    private String stripeApiKey;
    
    @PostConstruct
    public void init() {
        Stripe.apiKey = stripeApiKey;
    }
    
    @Transactional
    public ApiResponse<Map<String, String>> createPaymentIntent(PaymentRequest request) {
        log.info("Creating payment intent for payment ID: {}", request.getPaymentId());
        
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        UserPrincipal userPrincipal = (UserPrincipal) authentication.getPrincipal();
        
        Payment payment = paymentRepository.findById(request.getPaymentId())
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found"));
        
        // Verify payment belongs to the authenticated user
        if (!payment.getLoan().getUser().getId().equals(userPrincipal.getId())) {
            throw new BadRequestException("You can only make payments for your own loans");
        }
        
        if (payment.getStatus() != Payment.PaymentStatus.PENDING) {
            throw new BadRequestException("Payment is not in pending status");
        }
        
        // Calculate total amount including late fee if applicable
        BigDecimal totalAmount = calculateTotalPaymentAmount(payment);
        
        try {
            // Create Stripe Payment Intent
            PaymentIntentCreateParams params = PaymentIntentCreateParams.builder()
                    .setAmount((long) (totalAmount.doubleValue() * 100)) // Convert to cents
                    .setCurrency("inr")
                    .addPaymentMethodType("card")
                    .putMetadata("payment_id", payment.getId().toString())
                    .putMetadata("loan_id", payment.getLoan().getId().toString())
                    .putMetadata("user_id", userPrincipal.getId().toString())
                    .setDescription("EMI Payment for Loan #" + payment.getLoan().getId())
                    .build();
            
            PaymentIntent paymentIntent = PaymentIntent.create(params);
            
            // Update payment with transaction details
            payment.setTransactionId(paymentIntent.getId());
            payment.setPaymentMethod(request.getPaymentMethod());
            paymentRepository.save(payment);
            
            Map<String, String> response = new HashMap<>();
            response.put("clientSecret", paymentIntent.getClientSecret());
            response.put("paymentIntentId", paymentIntent.getId());
            response.put("amount", totalAmount.toString());
            
            log.info("Payment intent created successfully: {}", paymentIntent.getId());
            
            return ApiResponse.success("Payment intent created successfully", response);
            
        } catch (StripeException e) {
            log.error("Error creating Stripe payment intent", e);
            throw new BadRequestException("Failed to create payment intent: " + e.getMessage());
        }
    }
    
    @Transactional
    public ApiResponse<PaymentDto> confirmPayment(String paymentIntentId) {
        log.info("Confirming payment for intent: {}", paymentIntentId);
        
        try {
            PaymentIntent paymentIntent = PaymentIntent.retrieve(paymentIntentId);
            
            if ("succeeded".equals(paymentIntent.getStatus())) {
                // Find payment by transaction ID
                Payment payment = paymentRepository.findByTransactionId(paymentIntentId)
                        .orElseThrow(() -> new ResourceNotFoundException("Payment not found for transaction: " + paymentIntentId));
                
                // Update payment status
                payment.setStatus(Payment.PaymentStatus.PAID);
                payment.setPaidAt(LocalDateTime.now());
                
                // Update late fee if applicable
                BigDecimal lateFee = calculateLateFee(payment);
                payment.setLateFee(lateFee);
                
                payment = paymentRepository.save(payment);
                
                // Send payment confirmation notification
                notificationService.sendPaymentConfirmationNotification(payment.getLoan().getUser(), payment);
                
                // Check if loan is fully paid
                checkLoanCompletion(payment.getLoan());
                
                PaymentDto paymentDto = paymentMapper.toDto(payment);
                
                log.info("Payment confirmed successfully for ID: {}", payment.getId());
                
                return ApiResponse.success("Payment confirmed successfully", paymentDto);
                
            } else {
                throw new BadRequestException("Payment not successful. Status: " + paymentIntent.getStatus());
            }
            
        } catch (StripeException e) {
            log.error("Error confirming payment", e);
            throw new BadRequestException("Failed to confirm payment: " + e.getMessage());
        }
    }
    
    @Transactional
    public ApiResponse<String> handleFailedPayment(String paymentIntentId, String failureReason) {
        log.info("Handling failed payment for intent: {}", paymentIntentId);
        
        Payment payment = paymentRepository.findByTransactionId(paymentIntentId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found for transaction: " + paymentIntentId));
        
        payment.setStatus(Payment.PaymentStatus.FAILED);
        paymentRepository.save(payment);
        
        // Send payment failure notification
        notificationService.sendPaymentFailureNotification(payment.getLoan().getUser(), payment, failureReason);
        
        log.info("Payment marked as failed for ID: {}", payment.getId());
        
        return ApiResponse.success("Payment failure recorded");
    }
    
    @Transactional(readOnly = true)
    public ApiResponse<List<PaymentDto>> getPaymentHistory(Long loanId) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        UserPrincipal userPrincipal = (UserPrincipal) authentication.getPrincipal();
        
        // Verify loan belongs to user (for customers)
        if (userPrincipal.getRole() == User.UserRole.CUSTOMER) {
            Loan loan = loanRepository.findByIdAndUserId(loanId, userPrincipal.getId())
                    .orElseThrow(() -> new ResourceNotFoundException("Loan not found"));
        }
        
        List<Payment> payments = paymentRepository.findByLoanIdOrderByEmiNumberAsc(loanId);
        List<PaymentDto> paymentDtos = payments.stream()
                .map(paymentMapper::toDto)
                .toList();
        
        return ApiResponse.success(paymentDtos);
    }
    
    @Transactional(readOnly = true)
    public ApiResponse<Page<PaymentDto>> getUserPayments(Long userId, int page, int size) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        UserPrincipal userPrincipal = (UserPrincipal) authentication.getPrincipal();
        
        // Customers can only view their own payments
        if (userPrincipal.getRole() == User.UserRole.CUSTOMER && !userPrincipal.getId().equals(userId)) {
            throw new BadRequestException("You can only view your own payments");
        }
        
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "dueDate"));
        Page<Payment> paymentsPage = paymentRepository.findByUserId(userId, pageable);
        Page<PaymentDto> paymentDtosPage = paymentsPage.map(paymentMapper::toDto);
        
        return ApiResponse.success(paymentDtosPage);
    }
    
    @Transactional(readOnly = true)
    public ApiResponse<List<PaymentDto>> getOverduePayments() {
        List<Payment> overduePayments = paymentRepository.findOverduePayments();
        
        // Update status to overdue
        overduePayments.forEach(payment -> {
            if (payment.getStatus() == Payment.PaymentStatus.PENDING) {
                payment.setStatus(Payment.PaymentStatus.OVERDUE);
            }
        });
        
        paymentRepository.saveAll(overduePayments);
        
        List<PaymentDto> paymentDtos = overduePayments.stream()
                .map(paymentMapper::toDto)
                .toList();
        
        return ApiResponse.success(paymentDtos);
    }
    
    @Transactional(readOnly = true)
    public ApiResponse<List<PaymentDto>> getUpcomingPayments(int days) {
        LocalDate startDate = LocalDate.now();
        LocalDate endDate = startDate.plusDays(days);
        
        List<Payment> upcomingPayments = paymentRepository.findPaymentsDueBetween(startDate, endDate);
        List<PaymentDto> paymentDtos = upcomingPayments.stream()
                .map(paymentMapper::toDto)
                .toList();
        
        return ApiResponse.success(paymentDtos);
    }
    
    @Transactional
    public void sendPaymentReminders() {
        log.info("Sending payment reminders");
        
        // Get payments due in next 3 days
        LocalDate reminderDate = LocalDate.now().plusDays(3);
        List<Payment> upcomingPayments = paymentRepository.findPaymentsDueOn(reminderDate);
        
        for (Payment payment : upcomingPayments) {
            if (payment.getReminderSentAt() == null) {
                try {
                    notificationService.sendPaymentReminderNotification(payment.getLoan().getUser(), payment);
                    payment.setReminderSentAt(LocalDateTime.now());
                    paymentRepository.save(payment);
                } catch (Exception e) {
                    log.error("Failed to send payment reminder for payment: {}", payment.getId(), e);
                }
            }
        }
        
        log.info("Payment reminders sent for {} payments", upcomingPayments.size());
    }
    
    @Transactional
    public void processOverduePayments() {
        log.info("Processing overdue payments");
        
        List<Payment> overduePayments = paymentRepository.findOverduePayments();
        
        for (Payment payment : overduePayments) {
            if (payment.getStatus() == Payment.PaymentStatus.PENDING) {
                payment.setStatus(Payment.PaymentStatus.OVERDUE);
                
                // Calculate and apply late fee
                BigDecimal lateFee = calculateLateFee(payment);
                payment.setLateFee(payment.getLateFee().add(lateFee));
                
                paymentRepository.save(payment);
                
                // Send overdue notification
                notificationService.sendOverduePaymentNotification(payment.getLoan().getUser(), payment);
            }
        }
        
        log.info("Processed {} overdue payments", overduePayments.size());
    }
    
    private BigDecimal calculateTotalPaymentAmount(Payment payment) {
        BigDecimal totalAmount = payment.getAmount();
        
        // Add late fee if payment is overdue
        if (payment.getDueDate().isBefore(LocalDate.now())) {
            BigDecimal lateFee = calculateLateFee(payment);
            totalAmount = totalAmount.add(lateFee);
        }
        
        return totalAmount;
    }
    
    private BigDecimal calculateLateFee(Payment payment) {
        if (!payment.getDueDate().isBefore(LocalDate.now())) {
            return BigDecimal.ZERO;
        }
        
        // Calculate late fee as 2% of EMI amount or minimum ₹500
        BigDecimal lateFeePercentage = payment.getAmount().multiply(BigDecimal.valueOf(0.02));
        BigDecimal minimumLateFee = BigDecimal.valueOf(500);
        
        return lateFeePercentage.max(minimumLateFee);
    }
    
    private void checkLoanCompletion(Loan loan) {
        List<Payment> pendingPayments = paymentRepository.findByLoanIdOrderByEmiNumberAsc(loan.getId())
                .stream()
                .filter(p -> p.getStatus() == Payment.PaymentStatus.PENDING || p.getStatus() == Payment.PaymentStatus.OVERDUE)
                .toList();
        
        if (pendingPayments.isEmpty()) {
            loan.setStatus(Loan.LoanStatus.CLOSED);
            loanRepository.save(loan);
            
            // Send loan completion notification
            notificationService.sendLoanCompletionNotification(loan.getUser(), loan);
            
            log.info("Loan {} marked as completed", loan.getId());
        }
    }
}
