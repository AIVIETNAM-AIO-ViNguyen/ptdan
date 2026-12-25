package com.example.vinguyen.controller;

import com.example.vinguyen.dto.ModerationDtos;
import com.example.vinguyen.security.CustomUserDetails;
import com.example.vinguyen.service.ReportService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/reports")
public class ReportController {

    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> submitReport(
            @AuthenticationPrincipal CustomUserDetails user,
            @Valid @RequestBody ModerationDtos.CreateReportRequest req) {
        ModerationDtos.ReportDto saved = reportService.submitReport(user.getId(), req);
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
                "message", "Cảm ơn bạn đã gửi báo cáo! Đội ngũ Quản trị viên UniTrade sẽ xem xét sớm nhất.",
                "report", saved
        ));
    }
}
