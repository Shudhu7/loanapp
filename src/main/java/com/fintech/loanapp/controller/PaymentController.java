package com.fintech.loanapp.controller;

import com.fintech.loanapp.dto.request.PaymentRequest;
import com.fintech.loanapp.dto.response.ApiResponse;
import com.fintech.loanapp.dto.response.PaymentDto;
import com.fintech.loanapp.service.PaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/payments")
@RequiredArgsConstructor
@Tag(name = "Payments", description = "Payment management APIs")
@SecurityRequirement(name = "bearerAuth")
public class PaymentController {
    
    private final PaymentService paymentService;
    
    @PostMapping("/create-intent")
    @Operation(summary = "Create payment intent", description = "Create Stripe payment intent for EMI payment")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<ApiResponse<Map<String, String>>> createPaymentIntent(
            @Valid @RequestBody PaymentRequest request) {
        
        log.info("Creating payment intent for payment ID: {}", request.getPaymentId());
        ApiResponse<Map<String, String>> response = paymentService.createPaymentIntent(request);
        return ResponseEntity.ok(response);
    }
    
    @PostMapping("/confirm/{paymentIntentId}")
    @Operation(summary = "Confirm payment", description = "Confirm successful payment")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<ApiResponse<PaymentDto>> confirmPayment(@PathVariable String paymentIntentId) {
        log.info("Confirming payment for intent: {}", paymentIntentId);
        ApiResponse<PaymentDto> response = paymentService.confirmPayment(paymentIntentId);
        return ResponseEntity.ok(response);
    }
    
    @GetMapping("/{loanId}/history")
    @Operation(summary = "Get payment history", description = "Get payment history for a loan")
    @PreAuthorize("hasRole('CUSTOMER') or hasRole('LOAN_OFFICER') or hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<List<PaymentDto>>> getPaymentHistory(@PathVariable Long loanId) {
        log.info("Fetching payment history for loan: {}", loanId);
        ApiResponse<List<PaymentDto>> response = paymentService.getPaymentHistory(loanId);
        return ResponseEntity.ok(response);
    }
    
    @GetMapping("/user/{userId}")
    @Operation(summary = "Get user payments", description = "Get all payments for a user")
    @PreAuthorize("hasRole('CUSTOMER') or hasRole('LOAN_OFFICER') or hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<Page<PaymentDto>>> getUserPayments(
            @PathVariable Long userId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        
        log.info("Fetching payments for user: {}", userId);
        ApiResponse<Page<PaymentDto>> response = paymentService.getUserPayments(userId, page, size);
        return ResponseEntity.ok(response);
    }
    
    @GetMapping("/overdue")
    @Operation(summary = "Get overdue payments", description = "Get all overdue payments")
    @PreAuthorize("hasRole('LOAN_OFFICER') or hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<List<PaymentDto>>> getOverduePayments() {
        log.info("Fetching overdue payments");
        ApiResponse<List<PaymentDto>> response = paymentService.getOverduePayments();
        return ResponseEntity.ok(response);
    }
    
    @GetMapping("/upcoming")
    @Operation(summary = "Get upcoming payments", description = "Get payments due in next N days")
    @PreAuthorize("hasRole('LOAN_OFFICER') or hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<List<PaymentDto>>> getUpcomingPayments(
            @RequestParam(defaultValue = "7") int days) {
        
        log.info("Fetching upcoming payments for next {} days", days);
        ApiResponse<List<PaymentDto>> response = paymentService.getUpcomingPayments(days);
        return ResponseEntity.ok(response);
    }
}