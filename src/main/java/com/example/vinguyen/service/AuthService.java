package com.example.vinguyen.service;

import com.example.vinguyen.dto.AuthDtos;
import com.example.vinguyen.exception.ApiException;
import com.example.vinguyen.model.Role;
import com.example.vinguyen.model.University;
import com.example.vinguyen.model.User;
import com.example.vinguyen.model.UserStatus;
import com.example.vinguyen.repository.UniversityRepository;
import com.example.vinguyen.repository.UserRepository;
import com.example.vinguyen.security.JwtService;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final UniversityRepository universityRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(
            UserRepository userRepository,
            UniversityRepository universityRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService) {
        this.userRepository = userRepository;
        this.universityRepository = universityRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    @Transactional
    public AuthDtos.AuthResponse register(AuthDtos.RegisterRequest req) {
        String email = req.email().trim().toLowerCase();

        // US01 / TC02: Strict .edu.vn multi-level educational email validation
        if (!TextNormalizer.isValidEduVnEmail(email)) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "Email phải thuộc đuôi giáo dục (.edu.vn)",
                    Map.of("email", "Email phải thuộc đuôi giáo dục (.edu.vn), ví dụ: sinhvien@haui.edu.vn hoặc name@sv.edu.vn")
            );
        }

        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "Email sinh viên này đã được đăng ký trên UniTrade",
                    Map.of("email", "Email đã tồn tại trong hệ thống")
            );
        }

        String phone = null;
        if (req.phone() != null && !req.phone().isBlank()) {
            phone = TextNormalizer.normalizePhone(req.phone());
            if (!TextNormalizer.isValidVnPhone(phone)) {
                throw new ApiException(
                        HttpStatus.BAD_REQUEST,
                        "Số điện thoại không hợp lệ (cần 10 chữ số đầu 03/05/07/08/09)",
                        Map.of("phone", "Vui lòng nhập số điện thoại Việt Nam gồm 10 chữ số")
                );
            }
        }

        University university = null;
        if (req.universityId() != null) {
            university = universityRepository.findById(req.universityId())
                    .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Trường đại học không hợp lệ"));
        } else {
            // Default to first available university if omitted
            university = universityRepository.findAllByOrderByNameAsc().stream().findFirst().orElse(null);
        }

        String activationCode = "UNI-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();

        User user = new User();
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        user.setFullName(TextNormalizer.sanitizePlainText(req.fullName()));
        user.setPhone(phone);
        user.setUniversity(university);
        user.setRole(Role.STUDENT);
        user.setStatus(UserStatus.ACTIVE);
        user.setActivationCode(activationCode);
        user.setEmailVerified(true);

        User saved = userRepository.save(user);
        String token = jwtService.generateToken(saved);

        return new AuthDtos.AuthResponse(
                token,
                "Bearer",
                "Đăng ký tài khoản sinh viên thành công! Mã kích hoạt đã gửi tới " + email,
                activationCode,
                AuthDtos.UserProfileDto.from(saved)
        );
    }

    public AuthDtos.AuthResponse login(AuthDtos.LoginRequest req) {
        String email = req.email().trim().toLowerCase();
        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Email hoặc mật khẩu không chính xác"));

        if (!passwordEncoder.matches(req.password(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Email hoặc mật khẩu không chính xác");
        }

        if (user.getStatus() == UserStatus.LOCKED) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Tài khoản của bạn đã bị khóa bởi Quản trị viên");
        }

        String token = jwtService.generateToken(user);
        return new AuthDtos.AuthResponse(
                token,
                "Bearer",
                "Đăng nhập thành công",
                null,
                AuthDtos.UserProfileDto.from(user)
        );
    }
}
