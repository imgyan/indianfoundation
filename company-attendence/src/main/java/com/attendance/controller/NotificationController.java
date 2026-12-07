package com.attendance.controller;

import java.util.List;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.attendance.service.NotificationService;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    private void requireAdmin(Authentication authentication) {
        boolean isAdmin = authentication != null
                && authentication.getAuthorities().stream()
                    .anyMatch(authority ->
                        "ROLE_ADMIN".equals(authority.getAuthority()));

        if (!isAdmin) {
            throw new AccessDeniedException("Admin access required.");
        }
    }

    @GetMapping
    public List<Map<String, Object>> getMyNotifications(
            Authentication authentication) {
        return notificationService.getMyNotifications(authentication.getName());
    }

    @GetMapping("/unread-count")
    public Map<String, Long> getUnreadCount(
            Authentication authentication) {
        return Map.of(
                "unreadCount",
                notificationService.getUnreadCount(authentication.getName()));
    }

    @PatchMapping("/{id}/read")
    public ResponseEntity<?> markAsRead(
            Authentication authentication,
            @PathVariable Long id) {
        try {
            notificationService.markAsRead(authentication.getName(), id);
            return ResponseEntity.ok(Map.of("message", "Notification marked as read."));
        } catch (RuntimeException ex) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", ex.getMessage()));
        }
    }

    @PatchMapping("/read-all")
    public Map<String, Object> markAllAsRead(
            Authentication authentication) {
        int updated = notificationService.markAllAsRead(authentication.getName());
        return Map.of(
                "message", "Notifications marked as read.",
                "updatedCount", updated);
    }

    @PostMapping("/admin/announcements")
    public ResponseEntity<?> publishAnnouncement(
            Authentication authentication,
            @RequestBody Map<String, Object> body) {

        requireAdmin(authentication);

        try {
            Long recipientEmployeeId = null;
            Object recipientValue = body.get("recipientEmployeeId");

            if (recipientValue != null && !recipientValue.toString().isBlank()) {
                try {
                    recipientEmployeeId = Long.valueOf(recipientValue.toString());
                } catch (NumberFormatException ex) {
                    return ResponseEntity.badRequest()
                            .body(Map.of("message", "Invalid employee selection."));
                }
            }

            int recipients = notificationService.publishAnnouncement(
                    body.get("title") == null ? null : body.get("title").toString(),
                    body.get("message") == null ? null : body.get("message").toString(),
                    recipientEmployeeId);

            return ResponseEntity.ok(Map.of(
                    "message", "Announcement published.",
                    "recipientCount", recipients));
        } catch (RuntimeException ex) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", ex.getMessage()));
        }
    }
}
