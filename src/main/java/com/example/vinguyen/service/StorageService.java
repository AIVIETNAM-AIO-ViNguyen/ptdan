package com.example.vinguyen.service;

import com.example.vinguyen.exception.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Supports Cloudinary image upload with automatic local fallback storage
 * (addresses US03 & Table 3.6 Risk #5).
 */
@Service
public class StorageService {

    private static final Logger log = LoggerFactory.getLogger(StorageService.class);
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("jpg", "jpeg", "png", "webp", "gif");
    private static final Pattern SECURE_URL_PATTERN = Pattern.compile("\"secure_url\"\\s*:\\s*\"([^\"]+)\"");

    private final Path localDir;
    private final String cloudName;
    private final String apiKey;
    private final String apiSecret;
    private final HttpClient httpClient;

    public StorageService(
            @Value("${unitrade.storage.local-dir:./uploads}") String localDir,
            @Value("${unitrade.cloudinary.cloud-name:}") String cloudName,
            @Value("${unitrade.cloudinary.api-key:}") String apiKey,
            @Value("${unitrade.cloudinary.api-secret:}") String apiSecret) {
        this.localDir = Paths.get(localDir).toAbsolutePath().normalize();
        this.cloudName = cloudName != null ? cloudName.trim() : "";
        this.apiKey = apiKey != null ? apiKey.trim() : "";
        this.apiSecret = apiSecret != null ? apiSecret.trim() : "";
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
        try {
            Files.createDirectories(this.localDir);
        } catch (IOException e) {
            log.warn("Could not initialize upload directory {}: {}", this.localDir, e.getMessage());
        }
    }

    public boolean isCloudinaryConfigured() {
        return !cloudName.isEmpty() && !apiKey.isEmpty() && !apiSecret.isEmpty();
    }

    public List<String> uploadImages(List<MultipartFile> files) {
        if (files == null || files.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Vui lòng chọn ít nhất một hình ảnh để tải lên");
        }
        if (files.size() > 8) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Mỗi tin đăng chỉ được tải lên tối đa 8 ảnh");
        }
        List<String> urls = new ArrayList<>();
        for (MultipartFile file : files) {
            urls.add(uploadSingleImage(file));
        }
        return urls;
    }

    public String uploadSingleImage(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Tệp ảnh rỗng");
        }
        String ext = extractAndValidateExtension(file);
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Không thể đọc tệp ảnh tải lên");
        }

        if (isCloudinaryConfigured()) {
            try {
                String cloudUrl = uploadToCloudinary(bytes, file.getContentType(), ext);
                if (cloudUrl != null) {
                    return cloudUrl;
                }
            } catch (Exception ex) {
                log.warn("Cloudinary upload failed, falling back to local storage: {}", ex.getMessage());
            }
        }

        return saveLocally(bytes, ext);
    }

    private String extractAndValidateExtension(MultipartFile file) {
        String original = file.getOriginalFilename();
        String ext = "";
        if (original != null && original.contains(".")) {
            ext = original.substring(original.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        }
        String contentType = file.getContentType() != null ? file.getContentType().toLowerCase(Locale.ROOT) : "";
        if (!ALLOWED_EXTENSIONS.contains(ext) || (!contentType.isEmpty() && !contentType.startsWith("image/"))) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "Định dạng ảnh không hợp lệ. Chỉ chấp nhận JPG, JPEG, PNG, WEBP, GIF"
            );
        }
        return ext;
    }

    private String saveLocally(byte[] bytes, String ext) {
        try {
            Files.createDirectories(localDir);
            String filename = "img_" + UUID.randomUUID().toString().replace("-", "") + "." + ext;
            Path target = localDir.resolve(filename);
            Files.write(target, bytes);
            return "/uploads/" + filename;
        } catch (IOException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Không thể lưu hình ảnh trên máy chủ");
        }
    }

    private String uploadToCloudinary(byte[] bytes, String contentType, String ext) throws Exception {
        long timestamp = Instant.now().getEpochSecond();
        String folder = "unitrade";
        String toSign = "folder=" + folder + "&timestamp=" + timestamp + apiSecret;
        String signature = sha1Hex(toSign);

        String mime = (contentType != null && contentType.startsWith("image/")) ? contentType : "image/" + ext;
        String dataUri = "data:" + mime + ";base64," + Base64.getEncoder().encodeToString(bytes);

        String form = "file=" + urlEncode(dataUri)
                + "&api_key=" + urlEncode(apiKey)
                + "&timestamp=" + timestamp
                + "&folder=" + urlEncode(folder)
                + "&signature=" + urlEncode(signature);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("https://api.cloudinary.com/v1_1/" + cloudName + "/image/upload"))
                .timeout(Duration.ofSeconds(15))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form))
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() >= 200 && response.statusCode() < 300) {
            Matcher m = SECURE_URL_PATTERN.matcher(response.body());
            if (m.find()) {
                return m.group(1).replace("\\/", "/");
            }
        }
        return null;
    }

    private static String urlEncode(String val) {
        return URLEncoder.encode(val, StandardCharsets.UTF_8);
    }

    private static String sha1Hex(String input) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-1");
        byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        for (byte b : digest) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }
}
