package com.fintech.loanapp.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;

@Slf4j
@Service
@RequiredArgsConstructor
public class EmailService {
    
    private final JavaMailSender mailSender;
    
    @Value("${spring.mail.username}")
    private String fromEmail;
    
    @Value("${app.frontend.url}")
    private String frontendUrl;
    
    @Value("${app.support.email}")
    private String supportEmail;
    
    public void sendEmail(String to, String subject, String body) {
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(fromEmail);
            message.setTo(to);
            message.setSubject(subject);
            message.setText(body);
            
            mailSender.send(message);
            log.info("Email sent successfully to: {}", to);
            
        } catch (Exception e) {
            log.error("Failed to send email to: {}", to, e);
            throw new RuntimeException("Failed to send email", e);
        }
    }
    
    public void sendHtmlEmail(String to, String subject, String htmlBody) {
        try {
            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, "UTF-8");
            
            helper.setFrom(fromEmail);
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(htmlBody, true);
            
            mailSender.send(mimeMessage);
            log.info("HTML email sent successfully to: {}", to);
            
        } catch (MessagingException e) {
            log.error("Failed to send HTML email to: {}", to, e);
            throw new RuntimeException("Failed to send HTML email", e);
        }
    }
    
    public void sendVerificationEmail(String email, String fullName, String token) {
        String subject = "Verify Your Email - LoanApp";
        String verificationUrl = frontendUrl + "/verify-email?token=" + token;
        
        String htmlBody = String.format("""
            <html>
            <body style="font-family: Arial, sans-serif; line-height: 1.6; color: #333;">
                <div style="max-width: 600px; margin: 0 auto; padding: 20px;">
                    <h2 style="color: #2c3e50;">Welcome to LoanApp!</h2>
                    <p>Dear %s,</p>
                    <p>Thank you for registering with LoanApp. To complete your registration, please verify your email address by clicking the button below:</p>
                    <div style="text-align: center; margin: 30px 0;">
                        <a href="%s" style="background-color: #3498db; color: white; padding: 12px 30px; text-decoration: none; border-radius: 5px; display: inline-block;">Verify Email</a>
                    </div>
                    <p>If the button above doesn't work, you can copy and paste the following link into your browser:</p>
                    <p style="word-break: break-all; color: #3498db;">%s</p>
                    <p><strong>Note:</strong> This verification link will expire in 24 hours.</p>
                    <hr style="border: none; border-top: 1px solid #eee; margin: 30px 0;">
                    <p style="font-size: 12px; color: #666;">
                        If you didn't create an account with LoanApp, please ignore this email.<br>
                        Need help? Contact us at <a href="mailto:%s">%s</a>
                    </p>
                </div>
            </body>
            </html>
            """, fullName, verificationUrl, verificationUrl, supportEmail, supportEmail);
        
        sendHtmlEmail(email, subject, htmlBody);
    }
    
    public void sendPasswordResetEmail(String email, String fullName, String token) {
        String subject = "Password Reset Request - LoanApp";
        String resetUrl = frontendUrl + "/reset-password?token=" + token;
        
        String htmlBody = String.format("""
            <html>
            <body style="font-family: Arial, sans-serif; line-height: 1.6; color: #333;">
                <div style="max-width: 600px; margin: 0 auto; padding: 20px;">
                    <h2 style="color: #2c3e50;">Password Reset Request</h2>
                    <p>Dear %s,</p>
                    <p>We received a request to reset your password for your LoanApp account. If you made this request, click the button below to reset your password:</p>
                    <div style="text-align: center; margin: 30px 0;">
                        <a href="%s" style="background-color: #e74c3c; color: white; padding: 12px 30px; text-decoration: none; border-radius: 5px; display: inline-block;">Reset Password</a>
                    </div>
                    <p>If the button above doesn't work, you can copy and paste the following link into your browser:</p>
                    <p style="word-break: break-all; color: #e74c3c;">%s</p>
                    <p><strong>Important:</strong></p>
                    <ul>
                        <li>This password reset link will expire in 1 hour</li>
                        <li>If you didn't request a password reset, please ignore this email</li>
                        <li>Your password will remain unchanged until you create a new one</li>
                    </ul>
                    <hr style="border: none; border-top: 1px solid #eee; margin: 30px 0;">
                    <p style="font-size: 12px; color: #666;">
                        For security reasons, we recommend using a strong password that includes uppercase and lowercase letters, numbers, and special characters.<br>
                        Need help? Contact us at <a href="mailto:%s">%s</a>
                    </p>
                </div>
            </body>
            </html>
            """, fullName, resetUrl, resetUrl, supportEmail, supportEmail);
        
        sendHtmlEmail(email, subject, htmlBody);
    }
    
    public void sendWelcomeEmail(String email, String fullName) {
        String subject = "Welcome to LoanApp - Your Journey Begins!";
        
        String htmlBody = String.format("""
            <html>
            <body style="font-family: Arial, sans-serif; line-height: 1.6; color: #333;">
                <div style="max-width: 600px; margin: 0 auto; padding: 20px;">
                    <h2 style="color: #27ae60;">Welcome to LoanApp, %s!</h2>
                    <p>Congratulations! Your email has been verified and your account is now active.</p>
                    <p>With LoanApp, you can:</p>
                    <ul style="color: #2c3e50;">
                        <li>Apply for personal, car, home, and business loans</li>
                        <li>Track your application status in real-time</li>
                        <li>Manage your EMI payments online</li>
                        <li>Access your loan statements and reports</li>
                        <li>Get AI-powered credit insights</li>
                    </ul>
                    <div style="text-align: center; margin: 30px 0;">
                        <a href="%s/dashboard" style="background-color: #27ae60; color: white; padding: 12px 30px; text-decoration: none; border-radius: 5px; display: inline-block;">Get Started</a>
                    </div>
                    <hr style="border: none; border-top: 1px solid #eee; margin: 30px 0;">
                    <p style="font-size: 12px; color: #666;">
                        Questions? We're here to help! Contact us at <a href="mailto:%s">%s</a><br>
                        Follow us on social media for updates and financial tips.
                    </p>
                </div>
            </body>
            </html>
            """, fullName, frontendUrl, supportEmail, supportEmail);
        
        sendHtmlEmail(email, subject, htmlBody);
    }
}