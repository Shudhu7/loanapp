package com.fintech.loanapp.service;

import com.fintech.loanapp.dto.request.*;
import com.fintech.loanapp.dto.response.ApiResponse;
import com.fintech.loanapp.dto.response.AuthResponse;
import com.fintech.loanapp.dto.response.UserDto;
import com.fintech.loanapp.entity.RefreshToken;
import com.fintech.loanapp.entity.User;
import com.fintech.loanapp.exception.ResourceNotFoundException;
import com.fintech.loanapp.exception.BadRequestException;
import com.fintech.loanapp.exception.UnauthorizedException;
import com.fintech.loanapp.mapper.UserMapper;
import com.fintech.loanapp.repository.RefreshTokenRepository;
import com.fintech.loanapp.repository.UserRepository;
import com.fintech.loanapp.security.JwtUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {
    
    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final AuthenticationManager authenticationManager;
    private final UserMapper userMapper;
    private final EmailService emailService;
    
    private static final int MAX_LOGIN_ATTEMPTS = 5;
    private static final long LOCK_DURATION_MINUTES = 30;
    
    @Transactional
    public ApiResponse<AuthResponse> register(RegisterRequest request) {
        log.info("Registering new user with email: {}", request.getEmail());
        
        // Check if user already exists
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new BadRequestException("Email is already registered");
        }
        
        // Validate PAN and Aadhar uniqueness if provided
        if (request.getPanNumber() != null && userRepository.existsByPanNumber(request.getPanNumber())) {
            throw new BadRequestException("PAN number is already registered");
        }
        
        if (request.getAadharNumber() != null && userRepository.existsByAadharNumber(request.getAadharNumber())) {
            throw new BadRequestException("Aadhar number is already registered");
        }
        
        // Create new user
        User user = User.builder()
                .fullName(request.getFullName())
                .email(request.getEmail().toLowerCase())
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .phone(request.getPhone())
                .address(request.getAddress())
                .panNumber(request.getPanNumber())
                .aadharNumber(request.getAadharNumber())
                .role(User.UserRole.CUSTOMER)
                .status(User.UserStatus.UNVERIFIED)
                .emailVerificationToken(UUID.randomUUID().toString())
                .failedLoginAttempts(0)
                .build();
        
        // Parse date of birth if provided
        if (request.getDateOfBirth() != null && !request.getDateOfBirth().isEmpty()) {
            try {
                user.setDateOfBirth(LocalDateTime.parse(request.getDateOfBirth()));
            } catch (Exception e) {
                log.warn("Invalid date of birth format: {}", request.getDateOfBirth());
            }
        }
        
        user = userRepository.save(user);
        
        // Send verification email
        emailService.sendVerificationEmail(user.getEmail(), user.getFullName(), user.getEmailVerificationToken());
        
        UserDto userDto = userMapper.toDto(user);
        
        return ApiResponse.success("Registration successful. Please check your email for verification.", userDto);
    }
    
    @Transactional
    public ApiResponse<String> verifyEmail(String token) {
        log.info("Verifying email with token: {}", token);
        
        User user = userRepository.findByEmailVerificationToken(token)
                .orElseThrow(() -> new BadRequestException("Invalid or expired verification token"));
        
        user.setStatus(User.UserStatus.ACTIVE);
        user.setEmailVerificationToken(null);
        userRepository.save(user);
        
        log.info("Email verified successfully for user: {}", user.getEmail());
        
        return ApiResponse.success("Email verified successfully. You can now login.");
    }
    
    @Transactional
    public ApiResponse<AuthResponse> login(LoginRequest request) {
        log.info("Login attempt for email: {}", request.getEmail());
        
        User user = userRepository.findByEmail(request.getEmail().toLowerCase())
                .orElseThrow(() -> new UnauthorizedException("Invalid email or password"));
        
        // Check if account is locked
        if (!user.isAccountNonLocked()) {
            throw new UnauthorizedException("Account is temporarily locked due to multiple failed login attempts");
        }
        
        // Check if account is disabled
        if (user.getStatus() == User.UserStatus.DISABLED) {
            throw new UnauthorizedException("Account is disabled. Please contact support.");
        }
        
        try {
            // Authenticate user
            Authentication authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(request.getEmail(), request.getPassword())
            );
            
            // Reset failed login attempts on successful login
            if (user.getFailedLoginAttempts() > 0) {
                user.setFailedLoginAttempts(0);
                user.setLockedUntil(null);
            }
            
            user.setLastLoginAt(LocalDateTime.now());
            userRepository.save(user);
            
            // Generate tokens
            String accessToken = jwtUtil.generateToken(user.getEmail(), user.getRole().name());
            String refreshToken = createRefreshToken(user);
            
            UserDto userDto = userMapper.toDto(user);
            
            AuthResponse authResponse = AuthResponse.builder()
                    .accessToken(accessToken)
                    .refreshToken(refreshToken)
                    .tokenType("Bearer")
                    .expiresIn(jwtUtil.getJwtExpiration() / 1000) // Convert to seconds
                    .user(userDto)
                    .build();
            
            log.info("Login successful for user: {}", user.getEmail());
            
            return ApiResponse.success("Login successful", authResponse);
            
        } catch (BadCredentialsException e) {
            // Handle failed login attempt
            handleFailedLogin(user);
            throw new UnauthorizedException("Invalid email or password");
        }
    }
    
    @Transactional
    public ApiResponse<AuthResponse> refreshToken(RefreshTokenRequest request) {
        log.info("Refreshing token: {}", request.getRefreshToken().substring(0, 10) + "...");
        
        RefreshToken refreshToken = refreshTokenRepository.findByToken(request.getRefreshToken())
                .orElseThrow(() -> new UnauthorizedException("Invalid refresh token"));
        
        if (refreshToken.getIsRevoked() || refreshToken.isExpired()) {
            throw new UnauthorizedException("Refresh token is expired or revoked");
        }
        
        User user = refreshToken.getUser();
        
        // Generate new access token
        String accessToken = jwtUtil.generateToken(user.getEmail(), user.getRole().name());
        
        // Generate new refresh token and revoke old one
        refreshToken.setIsRevoked(true);
        refreshTokenRepository.save(refreshToken);
        
        String newRefreshToken = createRefreshToken(user);
        
        UserDto userDto = userMapper.toDto(user);
        
        AuthResponse authResponse = AuthResponse.builder()
                .accessToken(accessToken)
                .refreshToken(newRefreshToken)
                .tokenType("Bearer")
                .expiresIn(jwtUtil.getJwtExpiration() / 1000)
                .user(userDto)
                .build();
        
        return ApiResponse.success("Token refreshed successfully", authResponse);
    }
    
    @Transactional
    public ApiResponse<String> logout() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        String email = authentication.getName();
        
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        
        // Revoke all refresh tokens for the user
        refreshTokenRepository.revokeAllByUserId(user.getId());
        
        log.info("User logged out: {}", email);
        
        return ApiResponse.success("Logged out successfully");
    }
    
    @Transactional
    public ApiResponse<String> forgotPassword(ForgotPasswordRequest request) {
        log.info("Password reset requested for email: {}", request.getEmail());
        
        User user = userRepository.findByEmail(request.getEmail().toLowerCase())
                .orElseThrow(() -> new ResourceNotFoundException("User not found with email: " + request.getEmail()));
        
        // Generate reset token
        String resetToken = UUID.randomUUID().toString();
        user.setPasswordResetToken(resetToken);
        user.setPasswordResetExpiresAt(LocalDateTime.now().plusHours(1)); // 1 hour expiry
        
        userRepository.save(user);
        
        // Send password reset email
        emailService.sendPasswordResetEmail(user.getEmail(), user.getFullName(), resetToken);
        
        return ApiResponse.success("Password reset email sent successfully");
    }
    
    @Transactional
    public ApiResponse<String> resetPassword(ResetPasswordRequest request) {
        log.info("Password reset attempt with token: {}", request.getToken());
        
        User user = userRepository.findByPasswordResetToken(request.getToken())
                .orElseThrow(() -> new BadRequestException("Invalid or expired password reset token"));
        
        // Check if token is expired
        if (user.getPasswordResetExpiresAt().isBefore(LocalDateTime.now())) {
            throw new BadRequestException("Password reset token has expired");
        }
        
        // Update password
        user.setPasswordHash(passwordEncoder.encode(request.getPassword()));
        user.setPasswordResetToken(null);
        user.setPasswordResetExpiresAt(null);
        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        
        userRepository.save(user);
        
        // Revoke all refresh tokens
        refreshTokenRepository.revokeAllByUserId(user.getId());
        
        log.info("Password reset successful for user: {}", user.getEmail());
        
        return ApiResponse.success("Password reset successful");
    }
    
    @Transactional
    public ApiResponse<String> changePassword(ChangePasswordRequest request) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        String email = authentication.getName();
        
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        
        // Verify current password
        if (!passwordEncoder.matches(request.getCurrentPassword(), user.getPasswordHash())) {
            throw new BadRequestException("Current password is incorrect");
        }
        
        // Update password
        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);
        
        // Revoke all refresh tokens to force re-login
        refreshTokenRepository.revokeAllByUserId(user.getId());
        
        log.info("Password changed successfully for user: {}", user.getEmail());
        
        return ApiResponse.success("Password changed successfully. Please login again.");
    }
    
    private String createRefreshToken(User user) {
        // Revoke existing active refresh tokens
        refreshTokenRepository.revokeAllByUserId(user.getId());
        
        String tokenValue = jwtUtil.generateRefreshToken(user.getEmail());
        
        RefreshToken refreshToken = RefreshToken.builder()
                .token(tokenValue)
                .user(user)
                .expiresAt(LocalDateTime.now().plusSeconds(jwtUtil.getRefreshTokenExpiration() / 1000))
                .isRevoked(false)
                .build();
        
        refreshTokenRepository.save(refreshToken);
        
        return tokenValue;
    }
    
    private void handleFailedLogin(User user) {
        int attempts = user.getFailedLoginAttempts() + 1;
        user.setFailedLoginAttempts(attempts);
        
        if (attempts >= MAX_LOGIN_ATTEMPTS) {
            user.setLockedUntil(LocalDateTime.now().plusMinutes(LOCK_DURATION_MINUTES));
            log.warn("Account locked for user: {} due to {} failed login attempts", user.getEmail(), attempts);
        }
        
        userRepository.save(user);
    }
    
    @Transactional
    public void cleanupExpiredTokens() {
        refreshTokenRepository.deleteExpiredAndRevokedTokens(LocalDateTime.now());
        log.info("Cleaned up expired and revoked refresh tokens");
    }
}