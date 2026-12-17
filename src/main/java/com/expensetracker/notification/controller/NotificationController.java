package com.expensetracker.notification.controller;

import com.expensetracker.notification.dto.InAppNotificationResponse;
import com.expensetracker.notification.dto.PushSubscriptionRequest;
import com.expensetracker.notification.dto.PushSubscriptionResponse;
import com.expensetracker.notification.service.MailAlertService;
import com.expensetracker.notification.service.NotificationCenterService;
import com.expensetracker.security.CustomUserDetails;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationCenterService notificationCenterService;
    private final MailAlertService mailAlertService;

    @GetMapping
    public ResponseEntity<List<InAppNotificationResponse>> listNotifications(
            @AuthenticationPrincipal CustomUserDetails principal) {
        return ResponseEntity.ok(notificationCenterService.getNotifications(principal.getUserId()));
    }

    @GetMapping("/unread-count")
    public ResponseEntity<Map<String, Long>> getUnreadCount(
            @AuthenticationPrincipal CustomUserDetails principal) {
        return ResponseEntity.ok(Map.of("unreadCount", notificationCenterService.getUnreadCount(principal.getUserId())));
    }

    @PatchMapping("/{id}/read")
    public ResponseEntity<InAppNotificationResponse> markAsRead(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable Long id) {
        return ResponseEntity.ok(notificationCenterService.markAsRead(principal.getUserId(), id));
    }

    @PostMapping("/mark-all-read")
    public ResponseEntity<Map<String, Integer>> markAllAsRead(
            @AuthenticationPrincipal CustomUserDetails principal) {
        return ResponseEntity.ok(Map.of("updated", notificationCenterService.markAllAsRead(principal.getUserId())));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteNotification(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable Long id) {
        notificationCenterService.deleteNotification(principal.getUserId(), id);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/clear-read")
    public ResponseEntity<Map<String, Integer>> clearReadNotifications(
            @AuthenticationPrincipal CustomUserDetails principal) {
        return ResponseEntity.ok(Map.of("deleted", notificationCenterService.clearReadNotifications(principal.getUserId())));
    }

    @PostMapping("/test-push")
    public ResponseEntity<InAppNotificationResponse> sendTestPush(
            @AuthenticationPrincipal CustomUserDetails principal) {
        return ResponseEntity.ok(mailAlertService.triggerTestPush(principal.getUserId()));
    }

    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamNotifications(
            @AuthenticationPrincipal CustomUserDetails principal) {
        return notificationCenterService.subscribe(principal.getUserId());
    }

    @GetMapping("/push-subscriptions")
    public ResponseEntity<List<PushSubscriptionResponse>> listPushSubscriptions(
            @AuthenticationPrincipal CustomUserDetails principal) {
        return ResponseEntity.ok(notificationCenterService.getPushSubscriptions(principal.getUserId()));
    }

    @PostMapping("/push-subscriptions")
    public ResponseEntity<PushSubscriptionResponse> registerPushSubscription(
            @AuthenticationPrincipal CustomUserDetails principal,
            @Valid @RequestBody PushSubscriptionRequest request) {
        return ResponseEntity.ok(notificationCenterService.registerPushSubscription(principal.getUserId(), request));
    }

    @DeleteMapping("/push-subscriptions/{id}")
    public ResponseEntity<Void> removePushSubscription(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable Long id) {
        notificationCenterService.removePushSubscription(principal.getUserId(), id);
        return ResponseEntity.noContent().build();
    }
}
