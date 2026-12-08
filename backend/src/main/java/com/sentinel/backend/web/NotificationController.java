package com.sentinel.backend.web;

import com.sentinel.backend.config.AuthUser;
import com.sentinel.backend.service.NotificationService;
import com.sentinel.backend.web.Dtos.NotificationDto;
import com.sentinel.backend.web.Dtos.UnreadCount;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {
    private final NotificationService notifications;

    public NotificationController(NotificationService notifications) { this.notifications = notifications; }

    @GetMapping
    public List<NotificationDto> list(@AuthenticationPrincipal AuthUser me) { return notifications.list(me); }

    @GetMapping("/unread-count")
    public UnreadCount unread(@AuthenticationPrincipal AuthUser me) { return new UnreadCount(notifications.unread(me)); }

    @PostMapping("/{id}/read")
    public NotificationDto read(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        return notifications.markRead(me, id);
    }

    @PostMapping("/read-all")
    public UnreadCount readAll(@AuthenticationPrincipal AuthUser me) {
        notifications.markAllRead(me);
        return new UnreadCount(0);
    }
}
