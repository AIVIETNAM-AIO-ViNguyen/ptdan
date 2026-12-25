package com.example.vinguyen.controller;

import com.example.vinguyen.dto.AuthDtos;
import com.example.vinguyen.dto.ModerationDtos;
import com.example.vinguyen.security.CustomUserDetails;
import com.example.vinguyen.service.UserService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/profile")
public class ProfileController {

    private final UserService userService;

    public ProfileController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    public ResponseEntity<AuthDtos.UserProfileDto> getProfile(@AuthenticationPrincipal CustomUserDetails user) {
        return ResponseEntity.ok(userService.getProfile(user.getId()));
    }

    @PutMapping
    public ResponseEntity<AuthDtos.UserProfileDto> updateProfile(
            @AuthenticationPrincipal CustomUserDetails user,
            @Valid @RequestBody AuthDtos.UpdateProfileRequest req) {
        return ResponseEntity.ok(userService.updateProfile(user.getId(), req));
    }

    @GetMapping("/notifications")
    public ResponseEntity<Map<String, Object>> getNotifications(@AuthenticationPrincipal CustomUserDetails user) {
        List<ModerationDtos.NotificationDto> items = userService.getNotifications(user.getId());
        long unread = userService.countUnreadNotifications(user.getId());
        return ResponseEntity.ok(Map.of("items", items, "unreadCount", unread));
    }

    @PatchMapping("/notifications/{id}/read")
    public ResponseEntity<Map<String, Object>> markRead(
            @AuthenticationPrincipal CustomUserDetails user,
            @PathVariable Long id) {
        userService.markNotificationRead(user.getId(), id);
        return ResponseEntity.ok(Map.of("message", "Đã đánh dấu đã đọc"));
    }

    @PatchMapping("/notifications/read-all")
    public ResponseEntity<Map<String, Object>> markAllRead(@AuthenticationPrincipal CustomUserDetails user) {
        userService.markAllNotificationsRead(user.getId());
        return ResponseEntity.ok(Map.of("message", "Đã đánh dấu tất cả thông báo là đã đọc"));
    }
}
