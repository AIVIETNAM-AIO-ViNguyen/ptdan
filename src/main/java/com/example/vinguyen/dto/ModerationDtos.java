package com.example.vinguyen.dto;

import com.example.vinguyen.model.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public class ModerationDtos {

    public record CreateReportRequest(
            @NotNull(message = "Thiếu mã bài đăng cần báo cáo")
            Long productId,

            @NotNull(message = "Vui lòng chọn lý do báo cáo vi phạm")
            ReportReason reason,

            @NotBlank(message = "Vui lòng mô tả chi tiết dấu hiệu vi phạm")
            @Size(min = 10, max = 1000, message = "Mô tả vi phạm cần từ 10 đến 1000 ký tự")
            String description
    ) {}

    public record AdminActionRequest(
            String reason
    ) {}

    public record ReportDto(
            Long id,
            String code,
            Long productId,
            String productCode,
            String productTitle,
            ProductStatus productStatus,
            Long productPrice,
            String productThumbnail,
            Long sellerId,
            String sellerName,
            String sellerEmail,
            UserStatus sellerStatus,
            Long reporterId,
            String reporterName,
            String reporterEmail,
            ReportReason reason,
            String reasonLabel,
            String description,
            ReportStatus status,
            String adminNote,
            long totalReportsOnProduct,
            boolean reachedThreshold,
            Instant createdAt,
            Instant resolvedAt
    ) {}

    public record NotificationDto(
            Long id,
            String title,
            String message,
            String type,
            boolean read,
            Long relatedProductId,
            Instant createdAt
    ) {
        public static NotificationDto from(Notification n) {
            return new NotificationDto(
                    n.getId(),
                    n.getTitle(),
                    n.getMessage(),
                    n.getType(),
                    n.isRead(),
                    n.getRelatedProductId(),
                    n.getCreatedAt()
            );
        }
    }

    public record TimeSeriesPoint(String label, long count) {}
    public record CategoryBreakdownPoint(String categoryName, long count, double percentage) {}
    public record UniversityBreakdownPoint(String universityCode, String universityShortName, long count) {}

    public record AdminStatsDto(
            String range,
            String timezone,
            long totalProducts,
            long availableProducts,
            long soldProducts,
            long lockedProducts,
            double soldRatePercent,
            long totalStudents,
            long lockedUsers,
            long pendingReports,
            long highPriorityProducts,
            List<TimeSeriesPoint> listingsTrend,
            List<CategoryBreakdownPoint> categoryBreakdown,
            List<UniversityBreakdownPoint> universityBreakdown
    ) {}
}
