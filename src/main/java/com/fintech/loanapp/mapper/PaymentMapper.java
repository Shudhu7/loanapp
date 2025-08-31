package com.fintech.loanapp.mapper;

import com.fintech.loanapp.dto.response.PaymentDto;
import com.fintech.loanapp.entity.Payment;
import org.springframework.stereotype.Component;

@Component
public class PaymentMapper {
    
    public PaymentDto toDto(Payment payment) {
        if (payment == null) {
            return null;
        }
        
        return PaymentDto.builder()
                .id(payment.getId())
                .emiNumber(payment.getEmiNumber())
                .dueDate(payment.getDueDate())
                .amount(payment.getAmount())
                .principalAmount(payment.getPrincipalAmount())
                .interestAmount(payment.getInterestAmount())
                .lateFee(payment.getLateFee())
                .status(payment.getStatus() != null ? payment.getStatus().name() : null)
                .transactionId(payment.getTransactionId())
                .paymentMethod(payment.getPaymentMethod())
                .paidAt(payment.getPaidAt())
                .createdAt(payment.getCreatedAt())
                .build();
    }
}
