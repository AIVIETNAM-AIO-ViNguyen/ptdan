package com.example.vinguyen.repository;

import com.example.vinguyen.model.Product;
import com.example.vinguyen.model.ProductStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product, Long>, JpaSpecificationExecutor<Product> {

    Optional<Product> findByCodeIgnoreCase(String code);

    List<Product> findBySellerIdOrderByCreatedAtDesc(Long sellerId);

    List<Product> findBySellerIdAndStatusOrderByCreatedAtDesc(Long sellerId, ProductStatus status);

    long countBySellerIdAndStatus(Long sellerId, ProductStatus status);

    long countByStatus(ProductStatus status);

    List<Product> findTop6ByStatusAndIdNotAndCategoryIdOrderByCreatedAtDesc(
            ProductStatus status, Long excludeId, Long categoryId);

    List<Product> findTop8ByStatusAndSearchTextContainingOrderByViewCountDesc(
            ProductStatus status, String normalizedKeyword);

    List<Product> findByCreatedAtAfter(Instant since);

    Page<Product> findAllByOrderByCreatedAtDesc(Pageable pageable);

    @Modifying
    @Query("UPDATE Product p SET p.viewCount = p.viewCount + 1 WHERE p.id = :id")
    void incrementViewCount(@Param("id") Long id);

    @Modifying
    @Query("UPDATE Product p SET p.createdAt = :createdAt WHERE p.id = :id")
    void updateCreatedAt(@Param("id") Long id, @Param("createdAt") Instant createdAt);
}
