package com.example.vinguyen.controller;

import com.example.vinguyen.dto.AuthDtos;
import com.example.vinguyen.dto.ModerationDtos;
import com.example.vinguyen.dto.ProductDtos;
import com.example.vinguyen.model.ReportStatus;
import com.example.vinguyen.model.UserStatus;
import com.example.vinguyen.service.AdminService;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    private final AdminService adminService;

    public AdminController(AdminService adminService) {
        this.adminService = adminService;
    }

    @GetMapping("/reports")
    public ResponseEntity<List<ModerationDtos.ReportDto>> listReports(
            @RequestParam(required = false) ReportStatus status,
            @RequestParam(defaultValue = "false") boolean thresholdOnly) {
        return ResponseEntity.ok(adminService.listReports(status, thresholdOnly));
    }

    @PostMapping("/reports/{id}/lock-product")
    public ResponseEntity<Map<String, Object>> lockProductFromReport(
            @PathVariable Long id,
            @RequestBody(required = false) ModerationDtos.AdminActionRequest req) {
        String reason = req != null ? req.reason() : null;
        ModerationDtos.ReportDto updated = adminService.lockProductFromReport(id, reason);
        return ResponseEntity.ok(Map.of(
                "message", "Đã khóa bài đăng vi phạm và gửi thông báo lý do tới người bán",
                "report", updated
        ));
    }

    @PostMapping("/reports/{id}/dismiss")
    public ResponseEntity<Map<String, Object>> dismissReport(
            @PathVariable Long id,
            @RequestBody(required = false) ModerationDtos.AdminActionRequest req) {
        String reason = req != null ? req.reason() : null;
        ModerationDtos.ReportDto updated = adminService.dismissReport(id, reason);
        return ResponseEntity.ok(Map.of(
                "message", "Đã bỏ qua báo cáo vi phạm",
                "report", updated
        ));
    }

    @GetMapping("/products")
    public ResponseEntity<Page<ProductDtos.ProductSummaryDto>> listProducts(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(adminService.listAllProducts(page, size));
    }

    @PostMapping("/products/{id}/lock")
    public ResponseEntity<Map<String, Object>> lockProduct(
            @PathVariable Long id,
            @RequestBody(required = false) ModerationDtos.AdminActionRequest req) {
        ProductDtos.ProductSummaryDto updated = adminService.lockProduct(id, req != null ? req.reason() : null);
        return ResponseEntity.ok(Map.of(
                "message", "Đã khóa bài đăng " + updated.code(),
                "product", updated
        ));
    }

    @PostMapping("/products/{id}/unlock")
    public ResponseEntity<Map<String, Object>> unlockProduct(@PathVariable Long id) {
        ProductDtos.ProductSummaryDto updated = adminService.unlockProduct(id);
        return ResponseEntity.ok(Map.of(
                "message", "Đã mở khóa bài đăng " + updated.code(),
                "product", updated
        ));
    }

    @GetMapping("/users")
    public ResponseEntity<List<AuthDtos.UserProfileDto>> listUsers() {
        return ResponseEntity.ok(adminService.listUsers());
    }

    @PostMapping("/users/{id}/lock")
    public ResponseEntity<Map<String, Object>> lockUser(
            @PathVariable Long id,
            @RequestBody(required = false) ModerationDtos.AdminActionRequest req) {
        AuthDtos.UserProfileDto updated = adminService.setUserStatus(id, UserStatus.LOCKED, req != null ? req.reason() : null);
        return ResponseEntity.ok(Map.of(
                "message", "Đã khóa tài khoản " + updated.email(),
                "user", updated
        ));
    }

    @PostMapping("/users/{id}/unlock")
    public ResponseEntity<Map<String, Object>> unlockUser(@PathVariable Long id) {
        AuthDtos.UserProfileDto updated = adminService.setUserStatus(id, UserStatus.ACTIVE, null);
        return ResponseEntity.ok(Map.of(
                "message", "Đã mở khóa tài khoản " + updated.email(),
                "user", updated
        ));
    }

    @GetMapping("/stats")
    public ResponseEntity<ModerationDtos.AdminStatsDto> getStats(
            @RequestParam(defaultValue = "30d") String range) {
        return ResponseEntity.ok(adminService.getStatistics(range));
    }
}
