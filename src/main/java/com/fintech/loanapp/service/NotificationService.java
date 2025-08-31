package com.fintech.loanapp.service;

import com.fintech.loanapp.entity.Loan;
import com.fintech.loanapp.entity.Notification;
import com.fintech.loanapp.entity.Payment;
import com.fintech.loanapp.entity.User;
import com.fintech.loanapp.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationService {
    
    private final NotificationRepository notificationRepository;
    private final EmailService emailService;
    
    @Transactional
    public void sendLoanApplicationNotification(User user, Loan loan) {
        log.info("Sending loan application notification for user: {}", user.getEmail());
        
        String subject = "Loan Application Received - LoanApp";
        String message = String.format(
            "Dear %s,\n\nYour loan application for ₹%s has been received successfully. " +
            "Application ID: %d\n\nOur team will review your application and get back to you within 2-3 business days.\n\n" +
            "Thank you for choosing LoanApp!",
            user.getFullName(), loan.getAmount(), loan.getId()
        );
        
        createAndSendNotification(user, subject, message, 
            Notification.NotificationChannel.EMAIL, 
            Notification.NotificationType.LOAN_STATUS_UPDATE);
    }
    
    @Transactional
    public void sendLoanApprovalNotification(User user, Loan loan) {
        log.info("Sending loan approval notification for user: {}", user.getEmail());
        
        String subject = "Loan Approved! - LoanApp";
        String message = String.format(
            "Congratulations %s!\n\nYour loan application (ID: %d) for ₹%s has been APPROVED!\n\n" +
            "Loan Details:\n" +
            "- Approved Amount: ₹%s\n" +
            "- Interest Rate: %.2f%%\n" +
            "- Monthly EMI: ₹%s\n" +
            "- Duration: %d months\n\n" +
            "The loan amount will be disbursed to your account within 1-2 business days.\n\n" +
            "Thank you for choosing LoanApp!",
            user.getFullName(), loan.getId(), loan.getAmount(), loan.getAmount(),
            loan.getInterestRate(), loan.getMonthlyEmi(), loan.getDurationMonths()
        );
        
        createAndSendNotification(user, subject, message, 
            Notification.NotificationChannel.EMAIL, 
            Notification.NotificationType.LOAN_APPROVED);
    }
    
    @Transactional
    public void sendLoanRejectionNotification(User user, Loan loan) {
        log.info("Sending loan rejection notification for user: {}", user.getEmail());
        
        String subject = "Loan Application Update - LoanApp";
        String message = String.format(
            "Dear %s,\n\nWe regret to inform you that your loan application (ID: %d) for ₹%s has not been approved.\n\n" +
            "Reason: %s\n\n" +
            "You can apply for a new loan after addressing the concerns mentioned above. " +
            "Our customer support team is available to help you understand the requirements better.\n\n" +
            "Thank you for your interest in LoanApp.",
            user.getFullName(), loan.getId(), loan.getAmount(), 
            loan.getRejectionReason() != null ? loan.getRejectionReason() : "Application does not meet current criteria"
        );
        
        createAndSendNotification(user, subject, message, 
            Notification.NotificationChannel.EMAIL, 
            Notification.NotificationType.LOAN_REJECTED);
    }
    
    @Transactional
    public void sendLoanDisbursementNotification(User user, Loan loan) {
        log.info("Sending loan disbursement notification for user: {}", user.getEmail());
        
        String subject = "Loan Disbursed Successfully - LoanApp";
        String message = String.format(
            "Dear %s,\n\nGreat news! Your loan amount of ₹%s has been successfully disbursed to your account.\n\n" +
            "Loan Details:\n" +
            "- Loan ID: %d\n" +
            "- Disbursed Amount: ₹%s\n" +
            "- Monthly EMI: ₹%s\n" +
            "- First EMI Due Date: %s\n\n" +
            "You can track your EMI schedule and make payments through our platform.\n\n" +
            "Thank you for choosing LoanApp!",
            user.getFullName(), loan.getAmount(), loan.getId(), loan.getAmount(),
            loan.getMonthlyEmi(), java.time.LocalDate.now().plusMonths(1)
        );
        
        createAndSendNotification(user, subject, message, 
            Notification.NotificationChannel.EMAIL, 
            Notification.NotificationType.LOAN_STATUS_UPDATE);
    }
    
    @Transactional
    public void sendPaymentReminderNotification(User user, Payment payment) {
        log.info("Sending payment reminder notification for user: {}", user.getEmail());
        
        String subject = "EMI Payment Reminder - LoanApp";
        String message = String.format(
            "Dear %s,\n\nThis is a friendly reminder that your EMI payment is due soon.\n\n" +
            "Payment Details:\n" +
            "- Loan ID: %d\n" +
            "- EMI Number: %d\n" +
            "- Amount Due: ₹%s\n" +
            "- Due Date: %s\n\n" +
            "Please make your payment before the due date to avoid late fees.\n" +
            "You can make payment through our platform or mobile app.\n\n" +
            "Thank you!",
            user.getFullName(), payment.getLoan().getId(), payment.getEmiNumber(),
            payment.getAmount(), payment.getDueDate()
        );
        
        createAndSendNotification(user, subject, message, 
            Notification.NotificationChannel.EMAIL, 
            Notification.NotificationType.EMI_REMINDER);
    }
    
    @Transactional
    public void sendPaymentConfirmationNotification(User user, Payment payment) {
        log.info("Sending payment confirmation notification for user: {}", user.getEmail());
        
        String subject = "Payment Received Successfully - LoanApp";
        String message = String.format(
            "Dear %s,\n\nYour EMI payment has been received successfully!\n\n" +
            "Payment Details:\n" +
            "- Loan ID: %d\n" +
            "- EMI Number: %d\n" +
            "- Amount Paid: ₹%s\n" +
            "- Payment Date: %s\n" +
            "- Transaction ID: %s\n\n" +
            "Thank you for your timely payment!\n" +
            "Your next EMI is due on %s.",
            user.getFullName(), payment.getLoan().getId(), payment.getEmiNumber(),
            payment.getAmount(), payment.getPaidAt().toLocalDate(), payment.getTransactionId(),
            payment.getDueDate().plusMonths(1)
        );
        
        createAndSendNotification(user, subject, message, 
            Notification.NotificationChannel.EMAIL, 
            Notification.NotificationType.PAYMENT_SUCCESS);
    }
    
    @Transactional
    public void sendPaymentFailureNotification(User user, Payment payment, String reason) {
        log.info("Sending payment failure notification for user: {}", user.getEmail());
        
        String subject = "Payment Failed - LoanApp";
        String message = String.format(
            "Dear %s,\n\nWe were unable to process your EMI payment.\n\n" +
            "Payment Details:\n" +
            "- Loan ID: %d\n" +
            "- EMI Number: %d\n" +
            "- Amount: ₹%s\n" +
            "- Due Date: %s\n" +
            "- Failure Reason: %s\n\n" +
            "Please try again or contact our support team for assistance.\n" +
            "Late fees may apply if payment is not made by the due date.\n\n" +
            "Thank you!",
            user.getFullName(), payment.getLoan().getId(), payment.getEmiNumber(),
            payment.getAmount(), payment.getDueDate(), reason
        );
        
        createAndSendNotification(user, subject, message, 
            Notification.NotificationChannel.EMAIL, 
            Notification.NotificationType.PAYMENT_FAILED);
    }
    
    @Transactional
    public void sendOverduePaymentNotification(User user, Payment payment) {
        log.info("Sending overdue payment notification for user: {}", user.getEmail());
        
        String subject = "Urgent: EMI Payment Overdue - LoanApp";
        String message = String.format(
            "Dear %s,\n\nYour EMI payment is now OVERDUE. Immediate action is required.\n\n" +
            "Payment Details:\n" +
            "- Loan ID: %d\n" +
            "- EMI Number: %d\n" +
            "- Amount Due: ₹%s\n" +
            "- Original Due Date: %s\n" +
            "- Days Overdue: %d\n" +
            "- Late Fee: ₹%s\n\n" +
            "Please make the payment immediately to avoid additional charges and impact on your credit score.\n\n" +
            "For assistance, please contact our support team.",
            user.getFullName(), payment.getLoan().getId(), payment.getEmiNumber(),
            payment.getAmount(), payment.getDueDate(),
            java.time.LocalDate.now().toEpochDay() - payment.getDueDate().toEpochDay(),
            payment.getLateFee()
        );
        
        createAndSendNotification(user, subject, message, 
            Notification.NotificationChannel.EMAIL, 
            Notification.NotificationType.EMI_REMINDER);
    }
    
    @Transactional
    public void sendLoanCompletionNotification(User user, Loan loan) {
        log.info("Sending loan completion notification for user: {}", user.getEmail());
        
        String subject = "Loan Completed Successfully - LoanApp";
        String message = String.format(
            "Congratulations %s!\n\nYour loan (ID: %d) has been completed successfully!\n\n" +
            "All EMI payments have been received and your loan account is now closed.\n" +
            "Thank you for being a valued customer.\n\n" +
            "Feel free to apply for future loans with LoanApp!\n\n" +
            "Best regards,\n" +
            "LoanApp Team",
            user.getFullName(), loan.getId()
        );
        
        createAndSendNotification(user, subject, message, 
            Notification.NotificationChannel.EMAIL, 
            Notification.NotificationType.LOAN_STATUS_UPDATE);
    }
    
    @Transactional
    public void sendLoanClosureNotification(User user, Loan loan) {
        sendLoanCompletionNotification(user, loan); // Same as completion
    }
    
    private void createAndSendNotification(User user, String subject, String message, 
                                         Notification.NotificationChannel channel, 
                                         Notification.NotificationType type) {
        try {
            // Create notification record
            Notification notification = Notification.builder()
                    .user(user)
                    .subject(subject)
                    .message(message)
                    .channel(channel)
                    .type(type)
                    .isRead(false)
                    .build();
            
            notification = notificationRepository.save(notification);
            
            // Send email
            if (channel == Notification.NotificationChannel.EMAIL) {
                emailService.sendEmail(user.getEmail(), subject, message);
                notification.setSentAt(LocalDateTime.now());
                notificationRepository.save(notification);
            }
            
        } catch (Exception e) {
            log.error("Failed to send notification to user: {}", user.getEmail(), e);
        }
    }
}