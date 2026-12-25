package com.example.vinguyen.service;

import com.example.vinguyen.dto.AuthDtos;
import com.example.vinguyen.dto.ModerationDtos;
import com.example.vinguyen.dto.ProductDtos;
import com.example.vinguyen.exception.ApiException;
import com.example.vinguyen.model.*;
import com.example.vinguyen.repository.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class AdminService {

    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter DAY_FMT = DateTimeFormatter.ofPattern("dd/MM");

    private final ReportRepository reportRepository;
    private final ProductRepository productRepository;
    private final UserRepository userRepository;
    private final NotificationRepository notificationRepository;

    public AdminService(
            ReportRepository reportRepository,
            ProductRepository productRepository,
            UserRepository userRepository,
            NotificationRepository notificationRepository) {
        this.reportRepository = reportRepository;
        this.productRepository = productRepository;
        this.userRepository = userRepository;
        this.notificationRepository = notificationRepository;
    }

    public List<ModerationDtos.ReportDto> listReports(ReportStatus statusFilter, boolean thresholdOnly) {
        List<Report> reports = (statusFilter != null)
                ? reportRepository.findByStatusOrderByCreatedAtDesc(statusFilter)
                : reportRepository.findAllByOrderByCreatedAtDesc();

        Map<Long, Long> countsByProduct = new HashMap<>();
        for (Report r : reports) {
            countsByProduct.computeIfAbsent(r.getProduct().getId(), reportRepository::countByProductId);
        }

        return reports.stream()
                .map(r -> ReportService.toReportDto(r, countsByProduct.getOrDefault(r.getProduct().getId(), 1L)))
                .filter(dto -> !thresholdOnly || dto.reachedThreshold())
                .toList();
    }

    /**
     * US11 / TC13 / Table 3.31 Risk #4:
     * Atomically locks the reported listing, resolves all pending reports for that listing,
     * and creates a seller notification in a single DB Transaction.
     */
    @Transactional
    public ModerationDtos.ReportDto lockProductFromReport(Long reportId, String adminNote) {
        Report report = reportRepository.findById(reportId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy báo cáo vi phạm"));

        String reasonText = (adminNote != null && !adminNote.isBlank())
                ? TextNormalizer.sanitizePlainText(adminNote)
                : "Vi phạm quy định cộng đồng (" + report.getReason().getLabel() + ")";

        Product product = report.getProduct();
        lockProductAtomic(product, reasonText);

        Instant now = Instant.now();
        List<Report> pendingOnProduct = reportRepository.findByProductIdAndStatus(product.getId(), ReportStatus.PENDING);
        for (Report r : pendingOnProduct) {
            r.setStatus(ReportStatus.RESOLVED_LOCKED);
            r.setAdminNote(reasonText);
            r.setResolvedAt(now);
        }
        if (report.getStatus() == ReportStatus.PENDING) {
            report.setStatus(ReportStatus.RESOLVED_LOCKED);
            report.setAdminNote(reasonText);
            report.setResolvedAt(now);
            pendingOnProduct.add(report);
        }
        reportRepository.saveAll(pendingOnProduct);

        long totalCount = reportRepository.countByProductId(product.getId());
        return ReportService.toReportDto(report, totalCount);
    }

    @Transactional
    public ModerationDtos.ReportDto dismissReport(Long reportId, String adminNote) {
        Report report = reportRepository.findById(reportId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy báo cáo vi phạm"));

        report.setStatus(ReportStatus.DISMISSED);
        report.setAdminNote((adminNote != null && !adminNote.isBlank())
                ? TextNormalizer.sanitizePlainText(adminNote)
                : "Báo cáo không đủ căn cứ vi phạm");
        report.setResolvedAt(Instant.now());

        Report saved = reportRepository.save(report);
        return ReportService.toReportDto(saved, reportRepository.countByProductId(saved.getProduct().getId()));
    }

    @Transactional
    public ProductDtos.ProductSummaryDto lockProduct(Long productId, String reason) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy bài đăng"));
        String reasonText = (reason != null && !reason.isBlank())
                ? TextNormalizer.sanitizePlainText(reason)
                : "Bài đăng vi phạm chính sách đăng tin UniTrade";
        lockProductAtomic(product, reasonText);

        // Also mark any pending reports on this product as RESOLVED_LOCKED
        Instant now = Instant.now();
        List<Report> pending = reportRepository.findByProductIdAndStatus(product.getId(), ReportStatus.PENDING);
        for (Report r : pending) {
            r.setStatus(ReportStatus.RESOLVED_LOCKED);
            r.setAdminNote(reasonText);
            r.setResolvedAt(now);
        }
        reportRepository.saveAll(pending);

        return ProductDtos.ProductSummaryDto.from(product);
    }

    @Transactional
    public ProductDtos.ProductSummaryDto unlockProduct(Long productId) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy bài đăng"));
        product.setStatus(ProductStatus.AVAILABLE);
        product.setLockReason(null);
        Product saved = productRepository.save(product);

        Notification notif = new Notification();
        notif.setUser(product.getSeller());
        notif.setTitle("Bài đăng " + product.getCode() + " đã được mở khóa");
        notif.setMessage("Bài đăng \"" + product.getTitle() + "\" đã được Quản trị viên khôi phục hiển thị công khai.");
        notif.setType("SYSTEM");
        notif.setRelatedProductId(product.getId());
        notificationRepository.save(notif);

        return ProductDtos.ProductSummaryDto.from(saved);
    }

    private void lockProductAtomic(Product product, String reasonText) {
        product.setStatus(ProductStatus.LOCKED);
        product.setLockReason(reasonText);
        productRepository.save(product);

        Notification notif = new Notification();
        notif.setUser(product.getSeller());
        notif.setTitle("Bài đăng " + product.getCode() + " đã bị khóa");
        notif.setMessage("Bài đăng \"" + product.getTitle() + "\" đã bị gỡ khỏi hệ thống công khai. Lý do: " + reasonText);
        notif.setType("PRODUCT_LOCKED");
        notif.setRelatedProductId(product.getId());
        notificationRepository.save(notif);
    }

    public Page<ProductDtos.ProductSummaryDto> listAllProducts(int page, int size) {
        return productRepository.findAllByOrderByCreatedAtDesc(PageRequest.of(Math.max(0, page), Math.min(50, Math.max(1, size))))
                .map(ProductDtos.ProductSummaryDto::from);
    }

    public List<AuthDtos.UserProfileDto> listUsers() {
        return userRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(AuthDtos.UserProfileDto::from)
                .toList();
    }

    @Transactional
    public AuthDtos.UserProfileDto setUserStatus(Long userId, UserStatus status, String reason) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy người dùng"));
        if (user.getRole() == Role.ADMIN) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Không thể khóa tài khoản Quản trị viên");
        }
        user.setStatus(status);
        User saved = userRepository.save(user);

        if (status == UserStatus.LOCKED) {
            // Also hide/lock active listings of locked bad accounts
            List<Product> userProducts = productRepository.findBySellerIdAndStatusOrderByCreatedAtDesc(user.getId(), ProductStatus.AVAILABLE);
            for (Product p : userProducts) {
                p.setStatus(ProductStatus.LOCKED);
                p.setLockReason("Tài khoản người bán đã bị khóa: " + (reason != null ? TextNormalizer.sanitizePlainText(reason) : "Vi phạm quy định"));
            }
            productRepository.saveAll(userProducts);
        }
        return AuthDtos.UserProfileDto.from(saved);
    }

    /**
     * US12 / TC15 / Table 3.31 Risk #2:
     * Computes live statistics grouped strictly in Asia/Ho_Chi_Minh (+07:00) timezone.
     */
    public ModerationDtos.AdminStatsDto getStatistics(String range) {
        String resolvedRange = (range == null || range.isBlank()) ? "30d" : range.trim().toLowerCase(Locale.ROOT);
        int days = switch (resolvedRange) {
            case "7d" -> 7;
            case "weekly", "8w" -> 56;
            default -> 30;
        };

        List<Product> allProducts = productRepository.findAll();
        long totalProducts = allProducts.size();
        long availableProducts = allProducts.stream().filter(p -> p.getStatus() == ProductStatus.AVAILABLE).count();
        long soldProducts = allProducts.stream().filter(p -> p.getStatus() == ProductStatus.SOLD).count();
        long lockedProducts = allProducts.stream().filter(p -> p.getStatus() == ProductStatus.LOCKED).count();
        double soldRate = totalProducts > 0 ? Math.round((soldProducts * 1000.0) / totalProducts) / 10.0 : 0.0;

        long totalStudents = userRepository.countByRole(Role.STUDENT);
        long lockedUsers = userRepository.countByStatus(UserStatus.LOCKED);
        long pendingReports = reportRepository.countByStatus(ReportStatus.PENDING);

        long highPriorityProducts = reportRepository.countPendingGroupByProductId().stream()
                .filter(row -> ((Number) row[1]).longValue() >= ReportService.REPORT_ALERT_THRESHOLD)
                .count();

        // Build time series in Asia/Ho_Chi_Minh (+07:00)
        LocalDate todayVn = LocalDate.now(VN_ZONE);
        List<ModerationDtos.TimeSeriesPoint> trend = new ArrayList<>();

        if ("weekly".equals(resolvedRange) || "8w".equals(resolvedRange)) {
            int weeks = 8;
            for (int w = weeks - 1; w >= 0; w--) {
                LocalDate weekStart = todayVn.minusDays((long) w * 7 + 6);
                LocalDate weekEnd = todayVn.minusDays((long) w * 7);
                long count = allProducts.stream()
                        .filter(p -> {
                            LocalDate d = p.getCreatedAt().atZone(VN_ZONE).toLocalDate();
                            return !d.isBefore(weekStart) && !d.isAfter(weekEnd);
                        })
                        .count();
                String label = "Tuần " + weekStart.format(DAY_FMT) + "-" + weekEnd.format(DAY_FMT);
                trend.add(new ModerationDtos.TimeSeriesPoint(label, count));
            }
        } else {
            Map<LocalDate, Long> byDate = allProducts.stream()
                    .filter(p -> p.getCreatedAt().isAfter(Instant.now().minus(days + 1L, ChronoUnit.DAYS)))
                    .collect(Collectors.groupingBy(
                            p -> p.getCreatedAt().atZone(VN_ZONE).toLocalDate(),
                            Collectors.counting()
                    ));
            for (int i = days - 1; i >= 0; i--) {
                LocalDate date = todayVn.minusDays(i);
                trend.add(new ModerationDtos.TimeSeriesPoint(date.format(DAY_FMT), byDate.getOrDefault(date, 0L)));
            }
        }

        // Category breakdown
        Map<String, Long> byCategory = allProducts.stream()
                .collect(Collectors.groupingBy(p -> p.getCategory().getName(), Collectors.counting()));
        List<ModerationDtos.CategoryBreakdownPoint> catBreakdown = byCategory.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .map(e -> new ModerationDtos.CategoryBreakdownPoint(
                        e.getKey(),
                        e.getValue(),
                        totalProducts > 0 ? Math.round((e.getValue() * 1000.0) / totalProducts) / 10.0 : 0.0
                ))
                .toList();

        // University breakdown
        Map<University, Long> byUni = allProducts.stream()
                .collect(Collectors.groupingBy(Product::getUniversity, Collectors.counting()));
        List<ModerationDtos.UniversityBreakdownPoint> uniBreakdown = byUni.entrySet().stream()
                .sorted(Map.Entry.<University, Long>comparingByValue().reversed())
                .map(e -> new ModerationDtos.UniversityBreakdownPoint(
                        e.getKey().getCode(),
                        e.getKey().getShortName(),
                        e.getValue()
                ))
                .toList();

        return new ModerationDtos.AdminStatsDto(
                resolvedRange,
                "Asia/Ho_Chi_Minh (+07:00)",
                totalProducts,
                availableProducts,
                soldProducts,
                lockedProducts,
                soldRate,
                totalStudents,
                lockedUsers,
                pendingReports,
                highPriorityProducts,
                trend,
                catBreakdown,
                uniBreakdown
        );
    }
}
