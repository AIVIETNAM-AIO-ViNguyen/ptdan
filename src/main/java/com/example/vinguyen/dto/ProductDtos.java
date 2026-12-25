package com.example.vinguyen.dto;

import com.example.vinguyen.model.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public class ProductDtos {

    public record CreateProductRequest(
            @NotBlank(message = "Tiêu đề sản phẩm không được để trống")
            @Size(min = 4, max = 200, message = "Tiêu đề phải từ 4 đến 200 ký tự")
            String title,

            @NotBlank(message = "Mô tả chi tiết không được để trống")
            @Size(min = 10, max = 4000, message = "Mô tả chi tiết cần tối thiểu 10 ký tự")
            String description,

            @NotNull(message = "Vui lòng chọn danh mục sản phẩm")
            Long categoryId,

            Long universityId,

            @NotNull(message = "Vui lòng chọn tình trạng sản phẩm")
            ProductCondition condition,

            @NotNull(message = "Vui lòng chọn hình thức bán hoặc trao đổi")
            ListingType listingType,

            Long price,

            List<String> imageUrls
    ) {}

    public record UpdateProductRequest(
            @NotBlank(message = "Tiêu đề sản phẩm không được để trống")
            @Size(min = 4, max = 200)
            String title,

            @NotBlank(message = "Mô tả chi tiết không được để trống")
            @Size(min = 10, max = 4000)
            String description,

            @NotNull Long categoryId,
            Long universityId,
            @NotNull ProductCondition condition,
            @NotNull ListingType listingType,
            Long price,
            List<String> imageUrls
    ) {}

    public record StatusUpdateRequest(
            @NotNull(message = "Trạng thái không được để trống")
            ProductStatus status
    ) {}

    /**
     * Public seller info — NEVER includes phone number (US08 anti-scraping protection).
     */
    public record PublicSellerDto(
            Long id,
            String fullName,
            String avatarUrl,
            String universityCode,
            String universityShortName,
            Instant joinedAt,
            long activeListingCount
    ) {}

    public record ProductImageDto(
            Long id,
            String imageUrl,
            Integer sortOrder,
            boolean primaryImage
    ) {}

    public record CategorySummary(Long id, String slug, String name, String icon) {}

    public record ProductSummaryDto(
            Long id,
            String code,
            String title,
            Long price,
            ListingType listingType,
            ProductCondition condition,
            String conditionLabel,
            ProductStatus status,
            String lockReason,
            Long viewCount,
            String thumbnailUrl,
            int imageCount,
            CategorySummary category,
            AuthDtos.UniversitySummary university,
            Long sellerId,
            String sellerName,
            String sellerAvatarUrl,
            Instant createdAt
    ) {
        public static ProductSummaryDto from(Product p) {
            String thumb = p.getImages().isEmpty()
                    ? "/images/placeholder-item.svg"
                    : p.getImages().get(0).getImageUrl();
            CategorySummary cat = new CategorySummary(
                    p.getCategory().getId(),
                    p.getCategory().getSlug(),
                    p.getCategory().getName(),
                    p.getCategory().getIcon()
            );
            AuthDtos.UniversitySummary uni = new AuthDtos.UniversitySummary(
                    p.getUniversity().getId(),
                    p.getUniversity().getCode(),
                    p.getUniversity().getName(),
                    p.getUniversity().getShortName(),
                    p.getUniversity().getEmailDomain()
            );
            return new ProductSummaryDto(
                    p.getId(),
                    p.getCode(),
                    p.getTitle(),
                    p.getPrice(),
                    p.getListingType(),
                    p.getCondition(),
                    p.getCondition().getLabel(),
                    p.getStatus(),
                    p.getLockReason(),
                    p.getViewCount(),
                    thumb,
                    p.getImages().size(),
                    cat,
                    uni,
                    p.getSeller().getId(),
                    p.getSeller().getFullName(),
                    p.getSeller().getAvatarUrl(),
                    p.getCreatedAt()
            );
        }
    }

    public record ProductDetailDto(
            Long id,
            String code,
            String title,
            String description,
            Long price,
            ListingType listingType,
            ProductCondition condition,
            String conditionLabel,
            ProductStatus status,
            String lockReason,
            Long viewCount,
            List<ProductImageDto> images,
            CategorySummary category,
            AuthDtos.UniversitySummary university,
            PublicSellerDto seller,
            List<ProductSummaryDto> relatedProducts,
            Instant createdAt,
            Instant updatedAt
    ) {}

    public record SearchResponseDto(
            List<ProductSummaryDto> items,
            int page,
            int size,
            long totalElements,
            int totalPages,
            long responseTimeMs,
            String emptyMessage,
            List<String> suggestedKeywords
    ) {}

    public record ContactSellerResponse(
            Long productId,
            String sellerName,
            String phone,
            String zaloUrl,
            int remainingQuotaThisMinute,
            int maxQuotaPerMinute
    ) {}
}
