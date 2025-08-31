package com.fintech.loanapp.controller;

import com.fintech.loanapp.dto.request.LoanApplicationRequest;
import com.fintech.loanapp.dto.request.LoanApprovalRequest;
import com.fintech.loanapp.dto.response.ApiResponse;
import com.fintech.loanapp.dto.response.LoanDto;
import com.fintech.loanapp.service.LoanService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@Slf4j
@RestController
@RequestMapping("/loans")
@RequiredArgsConstructor
@Tag(name = "Loans", description = "Loan management APIs")
@SecurityRequirement(name = "bearerAuth")
public class LoanController {
    
    private final LoanService loanService;
    
    @PostMapping(value = "/apply", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Apply for loan", description = "Submit a new loan application with documents")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<ApiResponse<LoanDto>> applyForLoan(
            @Valid @ModelAttribute LoanApplicationRequest request,
            @RequestParam(required = false) List<MultipartFile> documents) {
        
        log.info("Loan application received for amount: {}", request.getAmount());
        ApiResponse<LoanDto> response = loanService.applyForLoan(request, documents);
        return ResponseEntity.ok(response);
    }
    
    @GetMapping("/{id}")
    @Operation(summary = "Get loan details", description = "Get loan details by ID")
    @PreAuthorize("hasRole('CUSTOMER') or hasRole('LOAN_OFFICER') or hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<LoanDto>> getLoan(@PathVariable Long id) {
        log.info("Fetching loan details for ID: {}", id);
        ApiResponse<LoanDto> response = loanService.getLoanById(id);
        return ResponseEntity.ok(response);
    }
    
    @GetMapping("/user/{userId}")
    @Operation(summary = "Get user loans", description = "Get all loans for a specific user")
    @PreAuthorize("hasRole('CUSTOMER') or hasRole('LOAN_OFFICER') or hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<Page<LoanDto>>> getUserLoans(
            @PathVariable Long userId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        
        log.info("Fetching loans for user ID: {}", userId);
        ApiResponse<Page<LoanDto>> response = loanService.getUserLoans(userId, page, size);
        return ResponseEntity.ok(response);
    }
    
    @GetMapping
    @Operation(summary = "Get all loans", description = "Get all loans with optional filters")
    @PreAuthorize("hasRole('LOAN_OFFICER') or hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<Page<LoanDto>>> getAllLoans(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String type) {
        
        log.info("Fetching all loans with filters - status: {}, type: {}", status, type);
        ApiResponse<Page<LoanDto>> response = loanService.getAllLoans(page, size, status, type);
        return ResponseEntity.ok(response);
    }
    
    @GetMapping("/pending")
    @Operation(summary = "Get pending loans", description = "Get all pending loans for review")
    @PreAuthorize("hasRole('LOAN_OFFICER') or hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<Page<LoanDto>>> getPendingLoans(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        
        log.info("Fetching pending loans");
        ApiResponse<Page<LoanDto>> response = loanService.getPendingLoans(page, size);
        return ResponseEntity.ok(response);
    }
    
    @PutMapping("/{id}/approve")
    @Operation(summary = "Approve/reject loan", description = "Approve or reject a loan application")
    @PreAuthorize("hasRole('LOAN_OFFICER') or hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<LoanDto>> approveLoan(
            @PathVariable Long id,
            @Valid @RequestBody LoanApprovalRequest request) {
        
        log.info("Processing loan approval/rejection for ID: {}", id);
        ApiResponse<LoanDto> response = loanService.approveLoan(id, request);
        return ResponseEntity.ok(response);
    }
    
    @PutMapping("/{id}/disburse")
    @Operation(summary = "Disburse loan", description = "Disburse approved loan amount")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<String>> disburseLoan(@PathVariable Long id) {
        log.info("Disbursing loan ID: {}", id);
        ApiResponse<String> response = loanService.disburseLoan(id);
        return ResponseEntity.ok(response);
    }
    
    @PutMapping("/{id}/close")
    @Operation(summary = "Close loan", description = "Close completed loan")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<String>> closeLoan(@PathVariable Long id) {
        log.info("Closing loan ID: {}", id);
        ApiResponse<String> response = loanService.closeLoan(id);
        return ResponseEntity.ok(response);
    }
}