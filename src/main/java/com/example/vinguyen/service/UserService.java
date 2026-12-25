package com.example.vinguyen.service;

import com.example.vinguyen.dto.AuthDtos;
import com.example.vinguyen.dto.ModerationDtos;
import com.example.vinguyen.exception.ApiException;
import com.example.vinguyen.model.Notification;
import com.example.vinguyen.model.University;
import com.example.vinguyen.model.User;
import com.example.vinguyen.repository.NotificationRepository;
import com.example.vinguyen.repository.UniversityRepository;
import com.example.vinguyen.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final UniversityRepository universityRepository;
    private final NotificationRepository notificationRepository;

    public UserService(
            UserRepository userRepository,
            UniversityRepository universityRepository,
            NotificationRepository notificationRepository) {
        this.userRepository = userRepository;
        this.universityRepository = universityRepository;
        this.notificationRepository = notificationRepository;
    }

    public User getUserEntity(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy người dùng"));
    }

    public AuthDtos.UserProfileDto getProfile(Long userId) {
        return AuthDtos.UserProfileDto.from(getUserEntity(userId));
    }

    @Transactional
    public AuthDtos.UserProfileDto updateProfile(Long userId, AuthDtos.UpdateProfileRequest req) {
        User user = getUserEntity(userId);
        user.setFullName(TextNormalizer.sanitizePlainText(req.fullName()));

        if (req.phone() != null && !req.phone().isBlank()) {
            String normalized = TextNormalizer.normalizePhone(req.phone());
            if (!TextNormalizer.isValidVnPhone(normalized)) {
                throw new ApiException(
                        HttpStatus.BAD_REQUEST,
                        "Số điện thoại không hợp lệ (cần 10 chữ số đầu 03/05/07/08/09)",
                        Map.of("phone", "Số điện thoại Việt Nam phải gồm 10 chữ số hợp lệ")
                );
            }
            user.setPhone(normalized);
        } else {
            user.setPhone(null);
        }

        if (req.universityId() != null) {
            University uni = universityRepository.findById(req.universityId())
                    .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Trường đại học không hợp lệ"));
            user.setUniversity(uni);
        }

        if (req.avatarUrl() != null && !req.avatarUrl().isBlank()) {
            user.setAvatarUrl(req.avatarUrl().trim());
        }

        return AuthDtos.UserProfileDto.from(userRepository.save(user));
    }

    public List<ModerationDtos.NotificationDto> getNotifications(Long userId) {
        return notificationRepository.findByUserIdOrderByCreatedAtDesc(userId)
                .stream()
                .map(ModerationDtos.NotificationDto::from)
                .toList();
    }

    public long countUnreadNotifications(Long userId) {
        return notificationRepository.countByUserIdAndReadFalse(userId);
    }

    @Transactional
    public void markNotificationRead(Long userId, Long notificationId) {
        Notification n = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy thông báo"));
        if (!n.getUser().getId().equals(userId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Không có quyền thao tác thông báo này");
        }
        n.setRead(true);
        notificationRepository.save(n);
    }

    @Transactional
    public void markAllNotificationsRead(Long userId) {
        List<Notification> list = notificationRepository.findByUserIdOrderByCreatedAtDesc(userId);
        for (Notification n : list) {
            if (!n.isRead()) {
                n.setRead(true);
            }
        }
        notificationRepository.saveAll(list);
    }
}
