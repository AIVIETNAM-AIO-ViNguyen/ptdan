package com.example.vinguyen.controller;

import com.example.vinguyen.dto.ProductDtos;
import com.example.vinguyen.model.ListingType;
import com.example.vinguyen.model.ProductCondition;
import com.example.vinguyen.model.ProductStatus;
import com.example.vinguyen.model.Role;
import com.example.vinguyen.security.CustomUserDetails;
import com.example.vinguyen.service.ProductService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/products")
public class ProductController {

    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    @GetMapping("/search")
    public ResponseEntity<ProductDtos.SearchResponseDto> search(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Long universityId,
            @RequestParam(required = false) String universityCode,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String categorySlug,
            @RequestParam(required = false) Long minPrice,
            @RequestParam(required = false) Long maxPrice,
            @RequestParam(required = false) ProductCondition condition,
            @RequestParam(required = false) ListingType listingType,
            @RequestParam(defaultValue = "newest") String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size) {

        ProductDtos.SearchResponseDto result = productService.searchProducts(
                q, universityId, universityCode, categoryId, categorySlug,
                minPrice, maxPrice, condition, listingType, sort, page, size);

        return ResponseEntity.ok()
                .header("X-Response-Time-Ms", String.valueOf(result.responseTimeMs()))
                .body(result);
    }

    @GetMapping("/suggestions")
    public ResponseEntity<List<Map<String, Object>>> suggestions(@RequestParam(defaultValue = "") String q) {
        return ResponseEntity.ok(productService.suggestKeywords(q));
    }

    @GetMapping("/{id:[0-9]+}")
    public ResponseEntity<ProductDtos.ProductDetailDto> detail(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails user) {
        Long viewerId = user != null ? user.getId() : null;
        boolean isAdmin = user != null && user.getRole() == Role.ADMIN;
        return ResponseEntity.ok(productService.getProductDetail(id, viewerId, isAdmin));
    }

    @PostMapping
    public ResponseEntity<ProductDtos.ProductSummaryDto> create(
            @AuthenticationPrincipal CustomUserDetails user,
            @Valid @RequestBody ProductDtos.CreateProductRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(productService.createProduct(user.getId(), req));
    }

    @PutMapping("/{id:[0-9]+}")
    public ResponseEntity<ProductDtos.ProductSummaryDto> update(
            @AuthenticationPrincipal CustomUserDetails user,
            @PathVariable Long id,
            @Valid @RequestBody ProductDtos.UpdateProductRequest req) {
        return ResponseEntity.ok(productService.updateProduct(user.getId(), id, req));
    }

    @GetMapping("/my")
    public ResponseEntity<List<ProductDtos.ProductSummaryDto>> myListings(
            @AuthenticationPrincipal CustomUserDetails user,
            @RequestParam(required = false) ProductStatus status) {
        return ResponseEntity.ok(productService.getMyListings(user.getId(), status));
    }

    @PatchMapping("/{id:[0-9]+}/status")
    public ResponseEntity<ProductDtos.ProductSummaryDto> updateStatus(
            @AuthenticationPrincipal CustomUserDetails user,
            @PathVariable Long id,
            @Valid @RequestBody ProductDtos.StatusUpdateRequest req) {
        return ResponseEntity.ok(productService.updateMyListingStatus(user.getId(), id, req.status()));
    }

    @PostMapping("/{id:[0-9]+}/contact")
    public ResponseEntity<ProductDtos.ContactSellerResponse> revealContact(
            @AuthenticationPrincipal CustomUserDetails user,
            @PathVariable Long id) {
        ProductDtos.ContactSellerResponse res = productService.revealSellerContact(user.getId(), id);
        return ResponseEntity.ok()
                .header("X-RateLimit-Remaining", String.valueOf(res.remainingQuotaThisMinute()))
                .body(res);
    }
}
