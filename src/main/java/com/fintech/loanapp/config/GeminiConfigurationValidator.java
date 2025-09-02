package com.fintech.loanapp.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class GeminiConfigurationValidator implements CommandLineRunner {
    
    private final GeminiConfig geminiConfig;
    
    @Override
    public void run(String... args) {
        validateGeminiConfiguration();
    }
    
    private void validateGeminiConfiguration() {
        log.info("Validating Gemini AI configuration...");
        
        if (!geminiConfig.isConfigured()) {
            log.warn("⚠️  Gemini AI is not configured properly:");
            log.warn("   - API key is missing or invalid");
            log.warn("   - AI credit scoring will use fallback logic");
            log.warn("   - Set GEMINI_API_KEY environment variable to enable AI features");
            logConfigurationSummary();
            return;
        }
        
        log.info("✅ Gemini API key is configured");
        log.info("📊 Model: {}", geminiConfig.getModel());
        log.info("🔗 Base URL: {}", geminiConfig.getBaseUrl());
        
        logConfigurationSummary();
    }
    
    public void logConfigurationSummary() {
        log.info("=== Gemini AI Configuration Summary ===");
        log.info("Status: {}", geminiConfig.isConfigured() ? "✅ CONFIGURED" : "❌ NOT CONFIGURED");
        log.info("Model: {}", geminiConfig.getModel());
        log.info("API URL: {}", geminiConfig.getApiUrl());
        
        if (geminiConfig.isConfigured()) {
            log.info("Features: AI Credit Scoring, Risk Assessment, Recommendations");
        } else {
            log.info("Features: Fallback Rule-based Scoring Only");
            log.info("To enable AI features, set environment variable: GEMINI_API_KEY");
        }
        log.info("=======================================");
    }
}