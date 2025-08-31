package com.fintech.loanapp.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentSchedulerService {
    
    private final PaymentService paymentService;
    
    // Send payment reminders daily at 10 AM
    @Scheduled(cron = "0 0 10 * * ?")
    public void sendDailyPaymentReminders() {
        log.info("Starting daily payment reminder job");
        try {
            paymentService.sendPaymentReminders();
        } catch (Exception e) {
            log.error("Error in payment reminder job", e);
        }
    }
    
    // Process overdue payments daily at 1 AM
    @Scheduled(cron = "0 0 1 * * ?")
    public void processOverduePayments() {
        log.info("Starting overdue payment processing job");
        try {
            paymentService.processOverduePayments();
        } catch (Exception e) {
            log.error("Error in overdue payment processing job", e);
        }
    }
}