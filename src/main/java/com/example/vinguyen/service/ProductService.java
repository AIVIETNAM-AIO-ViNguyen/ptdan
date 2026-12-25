package com.example.vinguyen.service;

import com.example.vinguyen.dto.AuthDtos;
import com.example.vinguyen.dto.ProductDtos;
import com.example.vinguyen.exception.ApiException;
import com.example.vinguyen.model.*;
import com.example.vinguyen.repository.CategoryRepository;
import com.example.vinguyen.repository.ProductRepository;
import com.example.vinguyen.repository.UniversityRepository;
import com.example.vinguyen.repository.UserRepository;
import com.example.vinguyen.security.PhoneRevealRateLimiter;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
public class ProductService {

    private static final List<String> DEFAULT_SUGGESTIONS = List.of(
            "Giải tích", "Giáo trình C++", "Laptop", "Bàn học", "Xe đạp", "Tai nghe", "Quạt điện"
    );

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final UniversityRepository universityRepository;
    private final UserRepository userRepository;
    private final PhoneRevealRateLimiter phoneRevealRateLimiter;

    public ProductService(
            ProductRepository productRepository,
            CategoryRepository categoryRepository,
            UniversityRepository universityRepository,
            UserRepository userRepository,
            PhoneRevealRateLimiter phoneRevealRateLimiter) {
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
        this.universityRepository = universityRepository;
        this.userRepository = userRepository;
        this.phoneRevealRateLimiter = phoneRevealRateLimiter;
    }

    /**
     * US05 + US06: Full-text accent-insensitive Vietnamese search & multi-criteria dynamic filtering.
     */
    public ProductDtos.SearchResponseDto searchProducts(
            String q,
            Long universityId,
            String universityCode,
            Long categoryId,
            String categorySlug,
            Long minPrice,
            Long maxPrice,
            ProductCondition condition,
            ListingType listingType,
            String sortBy,
            int page,
            int size) {

        long startNs = System.nanoTime();

        int safePage = Math.max(0, page);
        int safeSize = Math.min(48, Math.max(1, size));

        Sort sort = switch (sortBy != null ? sortBy.toLowerCase(Locale.ROOT) : "newest") {
            case "price_asc" -> Sort.by(Sort.Direction.ASC, "price").and(Sort.by(Sort.Direction.DESC, "createdAt"));
            case "price_desc" -> Sort.by(Sort.Direction.DESC, "price").and(Sort.by(Sort.Direction.DESC, "createdAt"));
            case "popular" -> Sort.by(Sort.Direction.DESC, "viewCount").and(Sort.by(Sort.Direction.DESC, "createdAt"));
            default -> Sort.by(Sort.Direction.DESC, "createdAt");
        };

        Pageable pageable = PageRequest.of(safePage, safeSize, sort);

        Specification<Product> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            // Only AVAILABLE listings appear in public search (TC11 / TC13)
            predicates.add(cb.equal(root.get("status"), ProductStatus.AVAILABLE));

            if (q != null && !q.isBlank()) {
                String normalized = TextNormalizer.toSearchKey(q);
                String[] tokens = normalized.split(" ");
                for (String token : tokens) {
                    if (!token.isBlank()) {
                        predicates.add(cb.like(root.get("searchText"), "%" + token + "%"));
                    }
                }
            }

            if (universityId != null) {
                predicates.add(cb.equal(root.get("university").get("id"), universityId));
            } else if (universityCode != null && !universityCode.isBlank()) {
                predicates.add(cb.equal(cb.upper(root.get("university").get("code")), universityCode.trim().toUpperCase(Locale.ROOT)));
            }

            if (categoryId != null) {
                predicates.add(cb.equal(root.get("category").get("id"), categoryId));
            } else if (categorySlug != null && !categorySlug.isBlank()) {
                predicates.add(cb.equal(root.get("category").get("slug"), categorySlug.trim().toLowerCase(Locale.ROOT)));
            }

            if (minPrice != null && minPrice >= 0) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("price"), minPrice));
            }
            if (maxPrice != null && maxPrice >= 0) {
                predicates.add(cb.lessThanOrEqualTo(root.get("price"), maxPrice));
            }
            if (condition != null) {
                predicates.add(cb.equal(root.get("condition"), condition));
            }
            if (listingType != null) {
                predicates.add(cb.equal(root.get("listingType"), listingType));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<Product> resultPage = productRepository.findAll(spec, pageable);
        List<ProductDtos.ProductSummaryDto> items = resultPage.getContent().stream()
                .map(ProductDtos.ProductSummaryDto::from)
                .toList();

        long elapsedMs = Math.max(1, (System.nanoTime() - startNs) / 1_000_000L);

        String emptyMsg = items.isEmpty() ? "Không tìm thấy sản phẩm phù hợp" : null;
        List<String> suggestions = items.isEmpty() ? DEFAULT_SUGGESTIONS : List.of();

        return new ProductDtos.SearchResponseDto(
                items,
                resultPage.getNumber(),
                resultPage.getSize(),
                resultPage.getTotalElements(),
                resultPage.getTotalPages(),
                elapsedMs,
                emptyMsg,
                suggestions
        );
    }

    /**
     * US05: Instant keyword suggestion dropdown.
     */
    public List<Map<String, Object>> suggestKeywords(String q) {
        if (q == null || q.isBlank()) {
            return List.of();
        }
        String normalized = TextNormalizer.toSearchKey(q);
        if (normalized.isBlank()) return List.of();

        return productRepository.findTop8ByStatusAndSearchTextContainingOrderByViewCountDesc(
                        ProductStatus.AVAILABLE, normalized)
                .stream()
                .map(p -> Map.<String, Object>of(
                        "id", p.getId(),
                        "title", p.getTitle(),
                        "price", p.getPrice(),
                        "listingType", p.getListingType().name(),
                        "universityCode", p.getUniversity().getCode(),
                        "thumbnailUrl", p.getImages().isEmpty() ? "/images/placeholder-item.svg" : p.getImages().get(0).getImageUrl()
                ))
                .toList();
    }

    /**
     * US07: Product detail page with image slider, seller info (without phone), and related products.
     */
    @Transactional
    public ProductDtos.ProductDetailDto getProductDetail(Long productId, Long viewerUserId, boolean viewerIsAdmin) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy bài đăng sản phẩm"));

        boolean isOwner = viewerUserId != null && product.getSeller().getId().equals(viewerUserId);
        if ((product.getStatus() == ProductStatus.LOCKED || product.getStatus() == ProductStatus.HIDDEN)
                && !isOwner && !viewerIsAdmin) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Bài đăng này hiện không còn hiển thị công khai");
        }

        productRepository.incrementViewCount(product.getId());
        long updatedViews = product.getViewCount() + 1;

        long activeCount = productRepository.countBySellerIdAndStatus(product.getSeller().getId(), ProductStatus.AVAILABLE);
        User seller = product.getSeller();
        ProductDtos.PublicSellerDto sellerDto = new ProductDtos.PublicSellerDto(
                seller.getId(),
                seller.getFullName(),
                seller.getAvatarUrl(),
                seller.getUniversity() != null ? seller.getUniversity().getCode() : product.getUniversity().getCode(),
                seller.getUniversity() != null ? seller.getUniversity().getShortName() : product.getUniversity().getShortName(),
                seller.getCreatedAt(),
                activeCount
        );

        List<ProductDtos.ProductImageDto> imageDtos = product.getImages().stream()
                .map(img -> new ProductDtos.ProductImageDto(img.getId(), img.getImageUrl(), img.getSortOrder(), img.isPrimaryImage()))
                .toList();

        List<ProductDtos.ProductSummaryDto> related = productRepository
                .findTop6ByStatusAndIdNotAndCategoryIdOrderByCreatedAtDesc(
                        ProductStatus.AVAILABLE, product.getId(), product.getCategory().getId())
                .stream()
                .map(ProductDtos.ProductSummaryDto::from)
                .toList();

        ProductDtos.CategorySummary cat = new ProductDtos.CategorySummary(
                product.getCategory().getId(),
                product.getCategory().getSlug(),
                product.getCategory().getName(),
                product.getCategory().getIcon()
        );
        AuthDtos.UniversitySummary uni = new AuthDtos.UniversitySummary(
                product.getUniversity().getId(),
                product.getUniversity().getCode(),
                product.getUniversity().getName(),
                product.getUniversity().getShortName(),
                product.getUniversity().getEmailDomain()
        );

        return new ProductDtos.ProductDetailDto(
                product.getId(),
                product.getCode(),
                product.getTitle(),
                product.getDescription(),
                product.getPrice(),
                product.getListingType(),
                product.getCondition(),
                product.getCondition().getLabel(),
                product.getStatus(),
                product.getLockReason(),
                updatedViews,
                imageDtos,
                cat,
                uni,
                sellerDto,
                related,
                product.getCreatedAt(),
                product.getUpdatedAt()
        );
    }

    /**
     * US03 / TC04 / TC05: Create new secondhand listing.
     */
    @Transactional
    public ProductDtos.ProductSummaryDto createProduct(Long sellerId, ProductDtos.CreateProductRequest req) {
        User seller = userRepository.findById(sellerId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy tài khoản người bán"));

        // TC05: Require price if SELL mode
        long resolvedPrice = validateAndResolvePrice(req.listingType(), req.price());

        Category category = categoryRepository.findById(req.categoryId())
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Danh mục sản phẩm không hợp lệ"));

        University university;
        if (req.universityId() != null) {
            university = universityRepository.findById(req.universityId())
                    .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Trường đại học không hợp lệ"));
        } else if (seller.getUniversity() != null) {
            university = seller.getUniversity();
        } else {
            university = universityRepository.findAllByOrderByNameAsc().stream().findFirst()
                    .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Vui lòng chọn trường đại học"));
        }

        String title = TextNormalizer.sanitizePlainText(req.title());
        String description = TextNormalizer.sanitizePlainText(req.description());

        Product product = new Product();
        product.setTitle(title);
        product.setDescription(description);
        product.setPrice(resolvedPrice);
        product.setListingType(req.listingType());
        product.setCondition(req.condition());
        product.setStatus(ProductStatus.AVAILABLE);
        product.setSeller(seller);
        product.setCategory(category);
        product.setUniversity(university);
        product.setSearchText(TextNormalizer.buildProductSearchText(
                title, description, category.getName(), university.getCode(), university.getName()));

        List<String> urls = (req.imageUrls() != null && !req.imageUrls().isEmpty())
                ? req.imageUrls()
                : List.of("/images/products/do-trao-doi-khac.jpg");

        int order = 0;
        for (String url : urls) {
            if (url != null && !url.isBlank()) {
                product.addImage(new ProductImage(url.trim(), order, order == 0));
                order++;
            }
        }
        if (product.getImages().isEmpty()) {
            product.addImage(new ProductImage("/images/products/do-trao-doi-khac.jpg", 0, true));
        }

        Product saved = productRepository.save(product);
        if (saved.getCode() == null || saved.getCode().isBlank()) {
            saved.setCode("#P" + saved.getId());
            saved = productRepository.save(saved);
        }
        return ProductDtos.ProductSummaryDto.from(saved);
    }

    /**
     * US09: Edit own listing.
     */
    @Transactional
    public ProductDtos.ProductSummaryDto updateProduct(Long sellerId, Long productId, ProductDtos.UpdateProductRequest req) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy bài đăng"));

        if (!product.getSeller().getId().equals(sellerId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Bạn không có quyền chỉnh sửa bài đăng này");
        }
        if (product.getStatus() == ProductStatus.LOCKED) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Bài đăng đã bị Quản trị viên khóa, không thể chỉnh sửa");
        }

        long resolvedPrice = validateAndResolvePrice(req.listingType(), req.price());
        Category category = categoryRepository.findById(req.categoryId())
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Danh mục sản phẩm không hợp lệ"));
        University university = req.universityId() != null
                ? universityRepository.findById(req.universityId())
                        .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Trường đại học không hợp lệ"))
                : product.getUniversity();

        String title = TextNormalizer.sanitizePlainText(req.title());
        String description = TextNormalizer.sanitizePlainText(req.description());

        product.setTitle(title);
        product.setDescription(description);
        product.setPrice(resolvedPrice);
        product.setListingType(req.listingType());
        product.setCondition(req.condition());
        product.setCategory(category);
        product.setUniversity(university);
        product.setSearchText(TextNormalizer.buildProductSearchText(
                title, description, category.getName(), university.getCode(), university.getName()));

        if (req.imageUrls() != null && !req.imageUrls().isEmpty()) {
            product.getImages().clear();
            int order = 0;
            for (String url : req.imageUrls()) {
                if (url != null && !url.isBlank()) {
                    product.addImage(new ProductImage(url.trim(), order, order == 0));
                    order++;
                }
            }
        }

        return ProductDtos.ProductSummaryDto.from(productRepository.save(product));
    }

    /**
     * US09 / TC11: Seller personal listings & status toggle (AVAILABLE / SOLD / HIDDEN).
     */
    public List<ProductDtos.ProductSummaryDto> getMyListings(Long sellerId, ProductStatus statusFilter) {
        List<Product> products = (statusFilter != null)
                ? productRepository.findBySellerIdAndStatusOrderByCreatedAtDesc(sellerId, statusFilter)
                : productRepository.findBySellerIdOrderByCreatedAtDesc(sellerId);
        return products.stream().map(ProductDtos.ProductSummaryDto::from).toList();
    }

    @Transactional
    public ProductDtos.ProductSummaryDto updateMyListingStatus(Long sellerId, Long productId, ProductStatus newStatus) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy bài đăng"));

        if (!product.getSeller().getId().equals(sellerId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Bạn không có quyền thay đổi trạng thái bài đăng này");
        }
        if (product.getStatus() == ProductStatus.LOCKED) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Bài đăng đang bị Quản trị viên khóa");
        }
        if (newStatus == ProductStatus.LOCKED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Trạng thái LOCKED chỉ dành cho Quản trị viên");
        }

        product.setStatus(newStatus);
        return ProductDtos.ProductSummaryDto.from(productRepository.save(product));
    }

    /**
     * US08 / TC10: Reveal seller phone & Zalo deep-link with Rate Limiting (10 requests/min/account -> 429).
     */
    public ProductDtos.ContactSellerResponse revealSellerContact(Long requesterUserId, Long productId) {
        PhoneRevealRateLimiter.RateLimitResult limit = phoneRevealRateLimiter.tryAcquire(requesterUserId);
        if (!limit.allowed()) {
            throw new ApiException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "Bạn đã vượt quá giới hạn 10 lần xem số điện thoại/phút. Vui lòng thử lại sau "
                            + limit.retryAfterSeconds() + " giây."
            );
        }

        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy bài đăng"));

        if (product.getStatus() == ProductStatus.LOCKED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Bài đăng này đã bị khóa do vi phạm");
        }

        User seller = product.getSeller();
        String phone = TextNormalizer.normalizePhone(seller.getPhone());
        if (phone == null || phone.isBlank()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Người bán chưa cập nhật số điện thoại liên hệ");
        }

        String zaloUrl = "https://zalo.me/" + phone;
        return new ProductDtos.ContactSellerResponse(
                product.getId(),
                seller.getFullName(),
                phone,
                zaloUrl,
                limit.remaining(),
                limit.limit()
        );
    }

    private long validateAndResolvePrice(ListingType listingType, Long price) {
        if (listingType == ListingType.EXCHANGE) {
            return price != null && price > 0 ? price : 0L;
        }
        if (price == null || price <= 0) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "Bắt buộc nhập giá bán hoặc chọn trao đổi",
                    Map.of("price", "Bắt buộc nhập giá bán lớn hơn 0 hoặc chuyển sang hình thức Trao đổi")
            );
        }
        if (price > 500_000_000L) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "Giá bán không hợp lệ (tối đa 500.000.000 VNĐ)",
                    Map.of("price", "Giá bán vượt quá mức hợp lý cho đồ cũ sinh viên")
            );
        }
        return price;
    }
}
