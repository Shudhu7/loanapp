package com.fintech.loanapp.dto.request;

import com.fintech.loanapp.entity.Loan;
import jakarta.validation.constraints.*;
import lombok.Data;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.util.List;

@Data
public class LoanApplicationRequest {
    
    @NotNull(message = "Loan type is required")
    private Loan.LoanType type;
    
    @NotNull(message = "Amount is required")
    @DecimalMin(value = "1000.0", message = "Minimum loan amount is 1000")
    @DecimalMax(value = "10000000.0", message = "Maximum loan amount is 10,000,000")
    private BigDecimal amount;
    
    @NotNull(message = "Duration is required")
    @Min(value = 6, message = "Minimum loan duration is 6 months")
    @Max(value = 360, message = "Maximum loan duration is 360 months")
    private Integer durationMonths;
    
    @NotBlank(message = "Purpose is required")
    @Size(max = 1000, message = "Purpose cannot exceed 1000 characters")
    private String purpose;
    
    @NotBlank(message = "Employment details are required")
    @Size(max = 2000, message = "Employment details cannot exceed 2000 characters")
    private String employmentDetails;
    
    @NotNull(message = "Monthly income is required")
    @DecimalMin(value = "10000.0", message = "Minimum monthly income is 10,000")
    private BigDecimal monthlyIncome;
    
    // File uploads will be handled separately in multipart form
    private List<MultipartFile> documents;
}

@Data
public class LoanApprovalRequest {
    
    @NotNull(message = "Approval decision is required")
    private Boolean approved;
    
    private String rejectionReason;
    
    private BigDecimal approvedAmount;
    
    private BigDecimal interestRate;
}