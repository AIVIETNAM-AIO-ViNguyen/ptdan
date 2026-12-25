package com.example.vinguyen.service;

import com.example.vinguyen.dto.ModerationDtos;
import com.example.vinguyen.exception.ApiException;
import com.example.vinguyen.model.*;
import com.example.vinguyen.repository.ProductRepository;
import com.example.vinguyen.repository.ReportRepository;
import com.example.vinguyen.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReportService {

    public static final long REPORT_ALERT_THRESHOLD = 3L;

    private final ReportRepository reportRepository;
    private final ProductRepository productRepository;
    private final UserRepository userRepository;

    public ReportService(
            ReportRepository reportRepository,
            ProductRepository productRepository,
            UserRepository userRepository) {
        this.reportRepository = reportRepository;
        this.productRepository = productRepository;
        this.userRepository = userRepository;
    }

    /**
     * US10 / TC12: Submit violation report with anti-duplicate check per account per listing.
     */
    @Transactional
    public ModerationDtos.ReportDto submitReport(Long reporterId, ModerationDtos.CreateReportRequest req) {
        User reporter = userRepository.findById(reporterId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy tài khoản người báo cáo"));

        Product product = productRepository.findById(req.productId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy bài đăng cần báo cáo"));

        if (product.getSeller().getId().equals(reporterId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Bạn không thể tự báo cáo bài đăng của chính mình");
        }

        // Prevent duplicate reports from same user on same product (Table 3.30 Risk #1)
        if (reportRepository.existsByReporterIdAndProductId(reporterId, product.getId())) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "Bạn đã gửi báo cáo vi phạm cho bài đăng này trước đó. Quản trị viên đang xử lý!"
            );
        }

        Report report = new Report();
        report.setProduct(product);
        report.setReporter(reporter);
        report.setReason(req.reason());
        report.setDescription(TextNormalizer.sanitizePlainText(req.description()));
        report.setStatus(ReportStatus.PENDING);

        Report saved = reportRepository.save(report);
        long totalReports = reportRepository.countByProductId(product.getId());
        return toReportDto(saved, totalReports);
    }

    public static ModerationDtos.ReportDto toReportDto(Report r, long totalReportsOnProduct) {
        Product p = r.getProduct();
        String thumb = p.getImages().isEmpty() ? "/images/placeholder-item.svg" : p.getImages().get(0).getImageUrl();
        return new ModerationDtos.ReportDto(
                r.getId(),
                "#R" + r.getId(),
                p.getId(),
                p.getCode(),
                p.getTitle(),
                p.getStatus(),
                p.getPrice(),
                thumb,
                p.getSeller().getId(),
                p.getSeller().getFullName(),
                p.getSeller().getEmail(),
                p.getSeller().getStatus(),
                r.getReporter().getId(),
                r.getReporter().getFullName(),
                r.getReporter().getEmail(),
                r.getReason(),
                r.getReason().getLabel(),
                r.getDescription(),
                r.getStatus(),
                r.getAdminNote(),
                totalReportsOnProduct,
                totalReportsOnProduct >= REPORT_ALERT_THRESHOLD,
                r.getCreatedAt(),
                r.getResolvedAt()
        );
    }
}
