package com.example.vinguyen.repository;

import com.example.vinguyen.model.University;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UniversityRepository extends JpaRepository<University, Long> {
    Optional<University> findByCodeIgnoreCase(String code);
    List<University> findAllByOrderByNameAsc();
}
