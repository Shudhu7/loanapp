package com.fintech.loanapp.service;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import javax.annotation.PostConstruct;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class FileStorageService {
    
    @Value("${aws.s3.bucket:}")
    private String s3BucketName;
    
    @Value("${aws.s3.region:us-east-1}")
    private String s3Region;
    
    @Value("${aws.access.key:}")
    private String awsAccessKey;
    
    @Value("${aws.secret.key:}")
    private String awsSecretKey;
    
    @Value("${cloudinary.cloud-name:}")
    private String cloudinaryCloudName;
    
    @Value("${cloudinary.api-key:}")
    private String cloudinaryApiKey;
    
    @Value("${cloudinary.api-secret:}")
    private String cloudinaryApiSecret;
    
    private S3Client s3Client;
    private Cloudinary cloudinary;
    private boolean useS3;
    
    @PostConstruct
    public void init() {
        // Determine which service to use based on configuration
        if (isS3Configured()) {
            initializeS3();
            useS3 = true;
            log.info("Initialized AWS S3 file storage");
        } else if (isCloudinaryConfigured()) {
            initializeCloudinary();
            useS3 = false;
            log.info("Initialized Cloudinary file storage");
        } else {
            log.warn("No file storage service configured. File uploads will fail.");
        }
    }
    
    private boolean isS3Configured() {
        return s3BucketName != null && !s3BucketName.isEmpty() &&
               awsAccessKey != null && !awsAccessKey.isEmpty() &&
               awsSecretKey != null && !awsSecretKey.isEmpty();
    }
    
    private boolean isCloudinaryConfigured() {
        return cloudinaryCloudName != null && !cloudinaryCloudName.isEmpty() &&
               cloudinaryApiKey != null && !cloudinaryApiKey.isEmpty() &&
               cloudinaryApiSecret != null && !cloudinaryApiSecret.isEmpty();
    }
    
    private void initializeS3() {
        AwsBasicCredentials awsCredentials = AwsBasicCredentials.create(awsAccessKey, awsSecretKey);
        s3Client = S3Client.builder()
                .region(Region.of(s3Region))
                .credentialsProvider(StaticCredentialsProvider.create(awsCredentials))
                .build();
    }
    
    private void initializeCloudinary() {
        cloudinary = new Cloudinary(ObjectUtils.asMap(
            "cloud_name", cloudinaryCloudName,
            "api_key", cloudinaryApiKey,
            "api_secret", cloudinaryApiSecret
        ));
    }
    
    public String uploadFile(MultipartFile file, String folder) throws IOException {
        if (useS3 && s3Client != null) {
            return uploadToS3(file, folder);
        } else if (!useS3 && cloudinary != null) {
            return uploadToCloudinary(file, folder);
        } else {
            throw new RuntimeException("No file storage service is configured");
        }
    }
    
    private String uploadToS3(MultipartFile file, String folder) throws IOException {
        String fileName = generateFileName(file.getOriginalFilename());
        String key = folder + "/" + fileName;
        
        try {
            PutObjectRequest putObjectRequest = PutObjectRequest.builder()
                    .bucket(s3BucketName)
                    .key(key)
                    .contentType(file.getContentType())
                    .contentLength(file.getSize())
                    .build();
            
            s3Client.putObject(putObjectRequest, RequestBody.fromInputStream(file.getInputStream(), file.getSize()));
            
            String fileUrl = String.format("https://%s.s3.%s.amazonaws.com/%s", s3BucketName, s3Region, key);
            log.info("File uploaded to S3: {}", fileUrl);
            
            return fileUrl;
            
        } catch (Exception e) {
            log.error("Failed to upload file to S3", e);
            throw new IOException("Failed to upload file to S3", e);
        }
    }
    
    @SuppressWarnings("unchecked")
    private String uploadToCloudinary(MultipartFile file, String folder) throws IOException {
        try {
            String fileName = generateFileName(file.getOriginalFilename());
            
            Map<String, Object> uploadResult = cloudinary.uploader().upload(file.getBytes(), 
                ObjectUtils.asMap(
                    "public_id", folder + "/" + fileName,
                    "resource_type", "auto"
                ));
            
            String fileUrl = (String) uploadResult.get("secure_url");
            log.info("File uploaded to Cloudinary: {}", fileUrl);
            
            return fileUrl;
            
        } catch (Exception e) {
            log.error("Failed to upload file to Cloudinary", e);
            throw new IOException("Failed to upload file to Cloudinary", e);
        }
    }
    
    private String generateFileName(String originalFileName) {
        String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
        String randomId = UUID.randomUUID().toString().substring(0, 8);
        
        if (originalFileName != null && originalFileName.contains(".")) {
            String extension = originalFileName.substring(originalFileName.lastIndexOf("."));
            return timestamp + "_" + randomId + extension;
        } else {
            return timestamp + "_" + randomId;
        }
    }
    
    public void deleteFile(String fileUrl) {
        if (useS3 && s3Client != null) {
            deleteFromS3(fileUrl);
        } else if (!useS3 && cloudinary != null) {
            deleteFromCloudinary(fileUrl);
        }
    }
    
    private void deleteFromS3(String fileUrl) {
        try {
            // Extract key from URL
            String key = fileUrl.substring(fileUrl.indexOf(".amazonaws.com/") + 14);
            s3Client.deleteObject(builder -> builder.bucket(s3BucketName).key(key));
            log.info("File deleted from S3: {}", key);
        } catch (Exception e) {
            log.error("Failed to delete file from S3: {}", fileUrl, e);
        }
    }
    
    private void deleteFromCloudinary(String fileUrl) {
        try {
            // Extract public_id from URL
            String publicId = extractPublicIdFromCloudinaryUrl(fileUrl);
            cloudinary.uploader().destroy(publicId, ObjectUtils.emptyMap());
            log.info("File deleted from Cloudinary: {}", publicId);
        } catch (Exception e) {
            log.error("Failed to delete file from Cloudinary: {}", fileUrl, e);
        }
    }
    
    private String extractPublicIdFromCloudinaryUrl(String url) {
        // Extract public_id from Cloudinary URL format
        String[] parts = url.split("/");
        String fileName = parts[parts.length - 1];
        return fileName.substring(0, fileName.lastIndexOf("."));
    }
}