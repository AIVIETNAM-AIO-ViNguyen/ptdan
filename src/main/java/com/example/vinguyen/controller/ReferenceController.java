package com.example.vinguyen.controller;

import com.example.vinguyen.model.Category;
import com.example.vinguyen.model.University;
import com.example.vinguyen.repository.CategoryRepository;
import com.example.vinguyen.repository.UniversityRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class ReferenceController {

    private final UniversityRepository universityRepository;
    private final CategoryRepository categoryRepository;

    public ReferenceController(UniversityRepository universityRepository, CategoryRepository categoryRepository) {
        this.universityRepository = universityRepository;
        this.categoryRepository = categoryRepository;
    }

    @GetMapping("/universities")
    public ResponseEntity<List<University>> getUniversities() {
        return ResponseEntity.ok(universityRepository.findAllByOrderByNameAsc());
    }

    @GetMapping("/categories")
    public ResponseEntity<List<Category>> getCategories() {
        return ResponseEntity.ok(categoryRepository.findAllByOrderByIdAsc());
    }

    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> health() {
        return ResponseEntity.ok(Map.of(
                "status", "UP",
                "service", "UniTrade API",
                "version", "3.0.0",
                "timestamp", Instant.now().toString()
        ));
    }
}
