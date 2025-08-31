=package com.fintech.loanapp.controller;

import com.fintech.loanapp.dto.response.ApiResponse;
import com.fintech.loanapp.dto.response.DashboardDto;
import com.fintech.loanapp.service.AdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/admin")
@RequiredArgsConstructor
@Tag(name = "Admin", description = "Admin management APIs")
@SecurityRequirement(name = "bearerAuth")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {
    
    private final AdminService adminService;
    
    @GetMapping("/dashboard")
    @Operation(summary = "Get admin dashboard", description = "Get comprehensive admin dashboard data")
    public ResponseEntity<ApiResponse<DashboardDto>> getDashboard() {
        log.info("Fetching admin dashboard data");
        ApiResponse<DashboardDto> response = adminService.getDashboardData();
        return ResponseEntity.ok(response);
    }
    
    @GetMapping("/statistics")
    @Operation(summary = "Get system statistics", description = "Get detailed system statistics")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getStatistics(
            @RequestParam(required = false) LocalDateTime startDate,
            @RequestParam(required = false) LocalDateTime endDate) {
        
        log.info("Fetching system statistics from {} to {}", startDate, endDate);
        ApiResponse<Map<String, Object>> response = adminService.getSystemStatistics(startDate, endDate);
        return ResponseEntity.ok(response);
    }
    
    @PostMapping("/users/{userId}/lock")
    @Operation(summary = "Lock user account", description = "Lock a user account")
    public ResponseEntity<ApiResponse<String>> lockUser(@PathVariable Long userId) {
        log.info("Locking user account: {}", userId);
        ApiResponse<String> response = adminService.lockUser(userId);
        return ResponseEntity.ok(response);
    }
    
    @PostMapping("/users/{userId}/unlock")
    @Operation(summary = "Unlock user account", description = "Unlock a user account")
    public ResponseEntity<ApiResponse<String>> unlockUser(@PathVariable Long userId) {
        log.info("Unlocking user account: {}", userId);
        ApiResponse<String> response = adminService.unlockUser(userId);
        return ResponseEntity.ok(response);
    }
    
    @PostMapping("/cleanup/expired-tokens")
    @Operation(summary = "Cleanup expired tokens", description = "Remove expired refresh tokens")
    public ResponseEntity<ApiResponse<String>> cleanupExpiredTokens() {
        log.info("Starting cleanup of expired tokens");
        ApiResponse<String> response = adminService.cleanupExpiredTokens();
        return ResponseEntity.ok(response);
    }
}
