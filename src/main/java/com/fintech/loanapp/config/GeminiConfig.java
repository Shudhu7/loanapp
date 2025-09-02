package com.fintech.loanapp.config;

import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;

import javax.annotation.PostConstruct;

@Slf4j
@Configuration
@Data
public class GeminiConfig {
    
    @Value("${gemini.api.key}")
    private String apiKey;
    
    @Value("${gemini.api.url}")
    private String apiUrl;
    
    @Value("${gemini.model}")
    private String model;
    
    private String baseUrl;
    
    @PostConstruct
    public void init() {
        if (apiKey == null || apiKey.isEmpty() || apiKey.equals("your-gemini-api-key")) {
            log.warn("Gemini API key is not configured. AI credit scoring will use fallback logic.");
        } else {
            log.info("Gemini AI configured with model: {}", model);
        }
        
        // Extract base URL from the configured URL template
        this.baseUrl = "https://generativelanguage.googleapis.com";
    }
    
    public String getGenerateContentUrl() {
        return String.format("/v1beta/models/%s:generateContent", model);
    }
    
    public boolean isConfigured() {
        return apiKey != null && !apiKey.isEmpty() && !apiKey.equals("your-gemini-api-key");
    }
}