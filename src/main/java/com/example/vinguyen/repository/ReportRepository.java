package com.example.vinguyen.repository;

import com.example.vinguyen.model.Report;
import com.example.vinguyen.model.ReportStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface ReportRepository extends JpaRepository<Report, Long> {
    boolean existsByReporterIdAndProductId(Long reporterId, Long productId);
    long countByProductId(Long productId);
    long countByProductIdAndStatus(Long productId, ReportStatus status);
    List<Report> findByProductIdAndStatus(Long productId, ReportStatus status);
    List<Report> findAllByOrderByCreatedAtDesc();
    List<Report> findByStatusOrderByCreatedAtDesc(ReportStatus status);
    long countByStatus(ReportStatus status);

    @Query("SELECT r.product.id, COUNT(r) FROM Report r WHERE r.status = 'PENDING' GROUP BY r.product.id")
    List<Object[]> countPendingGroupByProductId();
}
