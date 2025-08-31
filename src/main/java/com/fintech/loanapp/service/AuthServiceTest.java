package com.fintech.loanapp.service;

import com.fintech.loanapp.dto.request.LoginRequest;
import com.fintech.loanapp.dto.request.RegisterRequest;
import com.fintech.loanapp.dto.response.ApiResponse;
import com.fintech.loanapp.dto.response.AuthResponse;
import com.fintech.loanapp.dto.response.UserDto;
import com.fintech.loanapp.entity.User;
import com.fintech.loanapp.exception.BadRequestException;
import com.fintech.loanapp.exception.UnauthorizedException;
import com.fintech.loanapp.mapper.UserMapper;
import com.fintech.loanapp.repository.RefreshTokenRepository;
import com.fintech.loanapp.repository.UserRepository;
import com.fintech.loanapp.security.JwtUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {
    
    @Mock
    private UserRepository userRepository;
    
    @Mock
    private RefreshTokenRepository refreshTokenRepository;
    
    @Mock
    private PasswordEncoder passwordEncoder;
    
    @Mock
    private JwtUtil jwtUtil;
    
    @Mock
    private AuthenticationManager authenticationManager;
    
    @Mock
    private UserMapper userMapper;
    
    @Mock
    private EmailService emailService;
    
    @InjectMocks
    private AuthService authService;
    
    private User testUser;
    private RegisterRequest registerRequest;
    private LoginRequest loginRequest;
    
    @BeforeEach
    void setUp() {
        testUser = User.builder()
                .id(1L)
                .fullName("Test User")
                .email("test@example.com")
                .passwordHash("$2a$10$hashedPassword")
                .phone("1234567890")
                .role(User.UserRole.CUSTOMER)
                .status(User.UserStatus.ACTIVE)
                .failedLoginAttempts(0)
                .createdAt(LocalDateTime.now())
                .build();
        
        registerRequest = new RegisterRequest();
        registerRequest.setFullName("Test User");
        registerRequest.setEmail("test@example.com");
        registerRequest.setPassword("password123");
        registerRequest.setPhone("1234567890");
        
        loginRequest = new LoginRequest();
        loginRequest.setEmail("test@example.com");
        loginRequest.setPassword("password123");
    }
    
    @Test
    void register_Success() {
        // Given
        when(userRepository.existsByEmail(anyString())).thenReturn(false);
        when(passwordEncoder.encode(anyString())).thenReturn("$2a$10$hashedPassword");
        when(userRepository.save(any(User.class))).thenReturn(testUser);
        when(userMapper.toDto(any(User.class))).thenReturn(new UserDto());
        doNothing().when(emailService).sendVerificationEmail(anyString(), anyString(), anyString());
        
        // When
        ApiResponse<UserDto> response = authService.register(registerRequest);
        
        // Then
        assertTrue(response.isSuccess());
        assertEquals("Registration successful. Please check your email for verification.", response.getMessage());
        verify(userRepository).save(any(User.class));
        verify(emailService).sendVerificationEmail(anyString(), anyString(), anyString());
    }
    
    @Test
    void register_EmailAlreadyExists() {
        // Given
        when(userRepository.existsByEmail(anyString())).thenReturn(true);
        
        // When & Then
        BadRequestException exception = assertThrows(BadRequestException.class, 
            () -> authService.register(registerRequest));
        
        assertEquals("Email is already registered", exception.getMessage());
        verify(userRepository, never()).save(any(User.class));
    }
    
    @Test
    void login_Success() {
        // Given
        Authentication mockAuth = mock(Authentication.class);
        when(userRepository.findByEmail(anyString())).thenReturn(Optional.of(testUser));
        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class)))
            .thenReturn(mockAuth);
        when(jwtUtil.generateToken(anyString(), anyString())).thenReturn("jwt-token");
        when(jwtUtil.generateRefreshToken(anyString())).thenReturn("refresh-token");
        when(jwtUtil.getJwtExpiration()).thenReturn(3600000L);
        when(userMapper.toDto(any(User.class))).thenReturn(new UserDto());
        when(refreshTokenRepository.save(any())).thenReturn(null);
        
        // When
        ApiResponse<AuthResponse> response = authService.login(loginRequest);
        
        // Then
        assertTrue(response.isSuccess());
        assertEquals("Login successful", response.getMessage());
        assertNotNull(response.getData().getAccessToken());
        assertNotNull(response.getData().getRefreshToken());
    }
    
    @Test
    void login_InvalidCredentials() {
        // Given
        when(userRepository.findByEmail(anyString())).thenReturn(Optional.of(testUser));
        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class)))
            .thenThrow(new BadCredentialsException("Bad credentials"));
        
        // When & Then
        UnauthorizedException exception = assertThrows(UnauthorizedException.class,
            () -> authService.login(loginRequest));
        
        assertEquals("Invalid email or password", exception.getMessage());
        verify(userRepository).save(any(User.class)); // Failed attempt recorded
    }
    
    @Test
    void login_AccountLocked() {
        // Given
        testUser.setLockedUntil(LocalDateTime.now().plusHours(1));
        when(userRepository.findByEmail(anyString())).thenReturn(Optional.of(testUser));
        
        // When & Then
        UnauthorizedException exception = assertThrows(UnauthorizedException.class,
            () -> authService.login(loginRequest));
        
        assertEquals("Account is temporarily locked due to multiple failed login attempts", 
            exception.getMessage());
    }
    
    @Test
    void verifyEmail_Success() {
        // Given
        String token = "verification-token";
        testUser.setStatus(User.UserStatus.UNVERIFIED);
        testUser.setEmailVerificationToken(token);
        
        when(userRepository.findByEmailVerificationToken(token)).thenReturn(Optional.of(testUser));
        when(userRepository.save(any(User.class))).thenReturn(testUser);
        
        // When
        ApiResponse<String> response = authService.verifyEmail(token);
        
        // Then
        assertTrue(response.isSuccess());
        assertEquals("Email verified successfully. You can now login.", response.getMessage());
        assertEquals(User.UserStatus.ACTIVE, testUser.getStatus());
        assertNull(testUser.getEmailVerificationToken());
        verify(userRepository).save(testUser);
    }
    
    @Test
    void verifyEmail_InvalidToken() {
        // Given
        String token = "invalid-token";
        when(userRepository.findByEmailVerificationToken(token)).thenReturn(Optional.empty());
        
        // When & Then
        BadRequestException exception = assertThrows(BadRequestException.class,
            () -> authService.verifyEmail(token));
        
        assertEquals("Invalid or expired verification token", exception.getMessage());
    }
}