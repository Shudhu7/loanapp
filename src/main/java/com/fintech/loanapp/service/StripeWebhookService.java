package com.fintech.loanapp.service;

import com.fintech.loanapp.entity.Payment;
import com.fintech.loanapp.repository.PaymentRepository;
import com.stripe.Stripe;
import com.stripe.exception.SignatureVerificationException;
import com.stripe.model.Event;
import com.stripe.model.PaymentIntent;
import com.stripe.net.Webhook;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.PostConstruct;
import java.time.LocalDateTime;

@Slf4j
@Service
@RequiredArgsConstructor
public class StripeWebhookService {
    
    private final PaymentRepository paymentRepository;
    private final NotificationService notificationService;
    
    @Value("${stripe.api.key}")
    private String stripeApiKey;
    
    @Value("${stripe.webhook.secret}")
    private String webhookSecret;
    
    @PostConstruct
    public void init() {
        Stripe.apiKey = stripeApiKey;
    }
    
    @Transactional
    public void handleWebhook(String payload, String signature) {
        log.info("Processing Stripe webhook");
        
        Event event;
        
        try {
            event = Webhook.constructEvent(payload, signature, webhookSecret);
        } catch (SignatureVerificationException e) {
            log.error("Invalid signature for Stripe webhook", e);
            throw new RuntimeException("Invalid webhook signature");
        }
        
        switch (event.getType()) {
            case "payment_intent.succeeded":
                handlePaymentSuccess(event);
                break;
            case "payment_intent.payment_failed":
                handlePaymentFailure(event);
                break;
            default:
                log.info("Unhandled event type: {}", event.getType());
        }
    }
    
    private void handlePaymentSuccess(Event event) {
        PaymentIntent paymentIntent = (PaymentIntent) event.getDataObjectDeserializer().getObject().orElse(null);
        
        if (paymentIntent == null) {
            log.error("PaymentIntent is null in webhook event");
            return;
        }
        
        String paymentIntentId = paymentIntent.getId();
        log.info("Processing successful payment: {}", paymentIntentId);
        
        paymentRepository.findByTransactionId(paymentIntentId).ifPresent(payment -> {
            if (payment.getStatus() != Payment.PaymentStatus.PAID) {
                payment.setStatus(Payment.PaymentStatus.PAID);
                payment.setPaidAt(LocalDateTime.now());
                paymentRepository.save(payment);
                
                // Send confirmation notification
                notificationService.sendPaymentConfirmationNotification(payment.getLoan().getUser(), payment);
                
                log.info("Payment {} marked as paid via webhook", payment.getId());
            }
        });
    }
    
    private void handlePaymentFailure(Event event) {
        PaymentIntent paymentIntent = (PaymentIntent) event.getDataObjectDeserializer().getObject().orElse(null);
        
        if (paymentIntent == null) {
            log.error("PaymentIntent is null in webhook event");
            return;
        }
        
        String paymentIntentId = paymentIntent.getId();
        log.info("Processing failed payment: {}", paymentIntentId);
        
        paymentRepository.findByTransactionId(paymentIntentId).ifPresent(payment -> {
            if (payment.getStatus() != Payment.PaymentStatus.FAILED) {
                payment.setStatus(Payment.PaymentStatus.FAILED);
                paymentRepository.save(payment);
                
                String failureReason = paymentIntent.getLastPaymentError() != null ? 
                    paymentIntent.getLastPaymentError().getMessage() : "Unknown error";
                
                // Send failure notification
                notificationService.sendPaymentFailureNotification(payment.getLoan().getUser(), payment, failureReason);
                
                log.info("Payment {} marked as failed via webhook", payment.getId());
            }
        });
    }
}