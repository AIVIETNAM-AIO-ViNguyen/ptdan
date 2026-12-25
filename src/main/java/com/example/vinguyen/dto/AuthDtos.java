package com.example.vinguyen.dto;

import com.example.vinguyen.model.Role;
import com.example.vinguyen.model.User;
import com.example.vinguyen.model.UserStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public class AuthDtos {

    public record RegisterRequest(
            @NotBlank(message = "Họ và tên không được để trống")
            @Size(min = 2, max = 120, message = "Họ và tên phải từ 2 đến 120 ký tự")
            String fullName,

            @NotBlank(message = "Email sinh viên không được để trống")
            String email,

            @NotBlank(message = "Mật khẩu không được để trống")
            @Size(min = 6, max = 72, message = "Mật khẩu phải có ít nhất 6 ký tự")
            String password,

            String phone,
            Long universityId
    ) {}

    public record LoginRequest(
            @NotBlank(message = "Vui lòng nhập email sinh viên")
            String email,

            @NotBlank(message = "Vui lòng nhập mật khẩu")
            String password
    ) {}

    public record UpdateProfileRequest(
            @NotBlank(message = "Họ và tên không được để trống")
            @Size(min = 2, max = 120, message = "Họ và tên phải từ 2 đến 120 ký tự")
            String fullName,

            String phone,
            Long universityId,
            String avatarUrl
    ) {}

    public record UniversitySummary(
            Long id,
            String code,
            String name,
            String shortName,
            String emailDomain
    ) {}

    public record UserProfileDto(
            Long id,
            String email,
            String fullName,
            String phone,
            String avatarUrl,
            UniversitySummary university,
            Role role,
            UserStatus status,
            boolean emailVerified,
            Instant createdAt
    ) {
        public static UserProfileDto from(User u) {
            UniversitySummary uni = u.getUniversity() == null ? null : new UniversitySummary(
                    u.getUniversity().getId(),
                    u.getUniversity().getCode(),
                    u.getUniversity().getName(),
                    u.getUniversity().getShortName(),
                    u.getUniversity().getEmailDomain()
            );
            return new UserProfileDto(
                    u.getId(),
                    u.getEmail(),
                    u.getFullName(),
                    u.getPhone(),
                    u.getAvatarUrl(),
                    uni,
                    u.getRole(),
                    u.getStatus(),
                    u.isEmailVerified(),
                    u.getCreatedAt()
            );
        }
    }

    public record AuthResponse(
            String token,
            String tokenType,
            String message,
            String activationCode,
            UserProfileDto user
    ) {}
}
