package com.fintech.loanapp.service;

import com.fintech.loanapp.dto.response.ApiResponse;
import com.fintech.loanapp.entity.Loan;
import com.fintech.loanapp.entity.Payment;
import com.fintech.loanapp.entity.User;
import com.fintech.loanapp.exception.ResourceNotFoundException;
import com.fintech.loanapp.repository.LoanRepository;
import com.fintech.loanapp.repository.PaymentRepository;
import com.fintech.loanapp.security.UserPrincipal;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.element.Paragraph;
import com.itextpdf.layout.element.Table;
import com.itextpdf.layout.properties.TextAlignment;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class ReportService {
    
    private final LoanRepository loanRepository;
    private final PaymentRepository paymentRepository;
    
    public ResponseEntity<ByteArrayResource> generateLoanStatement(Long loanId) {
        log.info("Generating loan statement for loan: {}", loanId);
        
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        UserPrincipal userPrincipal = (UserPrincipal) authentication.getPrincipal();
        
        Loan loan;
        if (userPrincipal.getRole() == User.UserRole.CUSTOMER) {
            loan = loanRepository.findByIdAndUserId(loanId, userPrincipal.getId())
                    .orElseThrow(() -> new ResourceNotFoundException("Loan not found"));
        } else {
            loan = loanRepository.findById(loanId)
                    .orElseThrow(() -> new ResourceNotFoundException("Loan not found"));
        }
        
        List<Payment> payments = paymentRepository.findByLoanIdOrderByEmiNumberAsc(loanId);
        
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            PdfWriter writer = new PdfWriter(baos);
            PdfDocument pdfDoc = new PdfDocument(writer);
            Document document = new Document(pdfDoc);
            
            // Header
            document.add(new Paragraph("LOAN STATEMENT")
                    .setFontSize(20)
                    .setBold()
                    .setTextAlignment(TextAlignment.CENTER));
            
            document.add(new Paragraph("LoanApp - AI-Powered Loan Management")
                    .setFontSize(12)
                    .setTextAlignment(TextAlignment.CENTER));
            
            document.add(new Paragraph("\n"));
            
            // Loan Details
            document.add(new Paragraph("LOAN DETAILS").setBold());
            document.add(new Paragraph("Loan ID: " + loan.getId()));
            document.add(new Paragraph("Customer: " + loan.getUser().getFullName()));
            document.add(new Paragraph("Loan Type: " + loan.getType()));
            document.add(new Paragraph("Principal Amount: ₹" + loan.getAmount()));
            document.add(new Paragraph("Interest Rate: " + loan.getInterestRate() + "%"));
            document.add(new Paragraph("Loan Duration: " + loan.getDurationMonths() + " months"));
            document.add(new Paragraph("Monthly EMI: ₹" + loan.getMonthlyEmi()));
            document.add(new Paragraph("Total Amount: ₹" + loan.getTotalAmount()));
            document.add(new Paragraph("Status: " + loan.getStatus()));
            
            if (loan.getApprovedAt() != null) {
                document.add(new Paragraph("Approved Date: " + 
                    loan.getApprovedAt().format(DateTimeFormatter.ofPattern("dd-MM-yyyy"))));
            }
            
            if (loan.getDisbursedAt() != null) {
                document.add(new Paragraph("Disbursed Date: " + 
                    loan.getDisbursedAt().format(DateTimeFormatter.ofPattern("dd-MM-yyyy"))));
            }
            
            document.add(new Paragraph("\n"));
            
            // Payment Schedule
            document.add(new Paragraph("PAYMENT SCHEDULE").setBold());
            
            Table table = new Table(6);
            table.addHeaderCell("EMI No.");
            table.addHeaderCell("Due Date");
            table.addHeaderCell("Amount");
            table.addHeaderCell("Status");
            table.addHeaderCell("Paid Date");
            table.addHeaderCell("Transaction ID");
            
            for (Payment payment : payments) {
                table.addCell(payment.getEmiNumber().toString());
                table.addCell(payment.getDueDate().format(DateTimeFormatter.ofPattern("dd-MM-yyyy")));
                table.addCell("₹" + payment.getAmount());
                table.addCell(payment.getStatus().toString());
                table.addCell(payment.getPaidAt() != null ? 
                    payment.getPaidAt().format(DateTimeFormatter.ofPattern("dd-MM-yyyy")) : "-");
                table.addCell(payment.getTransactionId() != null ? payment.getTransactionId() : "-");
            }
            
            document.add(table);
            
            // Footer
            document.add(new Paragraph("\n"));
            document.add(new Paragraph("Generated on: " + 
                java.time.LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm:ss")))
                .setFontSize(10)
                .setTextAlignment(TextAlignment.RIGHT));
            
            document.close();
            
            ByteArrayResource resource = new ByteArrayResource(baos.toByteArray());
            
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=loan_statement_" + loanId + ".pdf")
                    .contentType(MediaType.APPLICATION_PDF)
                    .body(resource);
            
        } catch (Exception e) {
            log.error("Error generating PDF report for loan: {}", loanId, e);
            throw new RuntimeException("Failed to generate PDF report", e);
        }
    }
}