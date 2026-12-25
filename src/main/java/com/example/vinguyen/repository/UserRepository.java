package com.example.vinguyen.repository;

import com.example.vinguyen.model.Role;
import com.example.vinguyen.model.User;
import com.example.vinguyen.model.UserStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmailIgnoreCase(String email);
    boolean existsByEmailIgnoreCase(String email);
    long countByRole(Role role);
    long countByStatus(UserStatus status);
    List<User> findAllByOrderByCreatedAtDesc();
}
