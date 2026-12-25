package com.example.vinguyen.controller;

import com.example.vinguyen.service.StorageService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/uploads")
public class UploadController {

    private final StorageService storageService;

    public UploadController(StorageService storageService) {
        this.storageService = storageService;
    }

    @PostMapping("/images")
    public ResponseEntity<Map<String, Object>> uploadImages(@RequestParam("files") List<MultipartFile> files) {
        List<String> urls = storageService.uploadImages(files);
        return ResponseEntity.ok(Map.of(
                "urls", urls,
                "provider", storageService.isCloudinaryConfigured() ? "cloudinary" : "local-fallback",
                "count", urls.size()
        ));
    }
}
