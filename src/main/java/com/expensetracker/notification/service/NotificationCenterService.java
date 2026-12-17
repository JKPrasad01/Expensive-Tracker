package com.expensetracker.notification.service;

import com.expensetracker.exception.ResourceNotFoundException;
import com.expensetracker.notification.dto.ExpenseAlertPayload;
import com.expensetracker.notification.dto.InAppNotificationResponse;
import com.expensetracker.notification.dto.PushSubscriptionRequest;
import com.expensetracker.notification.dto.PushSubscriptionResponse;
import com.expensetracker.notification.entity.InAppNotification;
import com.expensetracker.notification.entity.NotificationSeverity;
import com.expensetracker.notification.entity.PushSubscription;
import com.expensetracker.notification.entity.UserAlertPreference;
import com.expensetracker.notification.repository.InAppNotificationRepository;
import com.expensetracker.notification.repository.PushSubscriptionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

@Service
@RequiredArgsConstructor
@Slf4j
public class NotificationCenterService {

    private static final long SSE_TIMEOUT_MS = 30 * 60 * 1000L;

    private final InAppNotificationRepository notificationRepository;
    private final PushSubscriptionRepository subscriptionRepository;
    private final Map<Long, CopyOnWriteArrayList<SseEmitter>> userEmitters = new ConcurrentHashMap<>();

    public SseEmitter subscribe(Long userId) {
        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);
        CopyOnWriteArrayList<SseEmitter> list = userEmitters.computeIfAbsent(userId, id -> new CopyOnWriteArrayList<>());
        list.add(emitter);

        Runnable cleanup = () -> removeEmitter(userId, emitter);
        emitter.onCompletion(cleanup);
        emitter.onTimeout(() -> {
            cleanup.run();
            emitter.complete();
        });
        emitter.onError(ex -> cleanup.run());

        try {
            emitter.send(SseEmitter.event()
                    .name("connected")
                    .data(Map.of("status", "connected", "timestamp", Instant.now().toString()), MediaType.APPLICATION_JSON));
        } catch (IOException ex) {
            removeEmitter(userId, emitter);
        }

        return emitter;
    }

    @Transactional(readOnly = true)
    public List<InAppNotificationResponse> getNotifications(Long userId) {
        return notificationRepository.findTop50ByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public long getUnreadCount(Long userId) {
        return notificationRepository.countByUserIdAndReadFalse(userId);
    }

    @Transactional
    public InAppNotificationResponse markAsRead(Long userId, Long notificationId) {
        InAppNotification notification = notificationRepository.findByIdAndUserId(notificationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found with id: " + notificationId));
        if (!notification.isRead()) {
            notification.setRead(true);
            notification = notificationRepository.save(notification);
        }
        return toResponse(notification);
    }

    @Transactional
    public int markAllAsRead(Long userId) {
        return notificationRepository.markAllReadByUserId(userId);
    }

    @Transactional
    public void deleteNotification(Long userId, Long notificationId) {
        InAppNotification notification = notificationRepository.findByIdAndUserId(notificationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found with id: " + notificationId));
        notificationRepository.delete(notification);
    }

    @Transactional
    public int clearReadNotifications(Long userId) {
        return notificationRepository.deleteReadByUserId(userId);
    }

    @Transactional
    public InAppNotificationResponse publishNotification(
            Long userId,
            String alertType,
            String title,
            String message,
            NotificationSeverity severity,
            String actionUrl,
            boolean deliverInApp,
            boolean deliverPush
    ) {
        InAppNotificationResponse response;
        if (deliverInApp) {
            InAppNotification entity = new InAppNotification();
            entity.setUserId(userId);
            entity.setAlertType(alertType);
            entity.setTitle(title);
            entity.setMessage(message);
            entity.setSeverity(severity != null ? severity : NotificationSeverity.INFO);
            entity.setActionUrl(actionUrl);
            entity.setRead(false);
            response = toResponse(notificationRepository.save(entity));
        } else {
            response = InAppNotificationResponse.builder()
                    .id(null)
                    .alertType(alertType)
                    .title(title)
                    .message(message)
                    .severity(severity != null ? severity : NotificationSeverity.INFO)
                    .actionUrl(actionUrl)
                    .read(true)
                    .createdAt(Instant.now())
                    .build();
        }

        if (deliverPush) {
            pushToUserStreams(userId, response);
            touchActiveSubscriptions(userId);
        }
        return response;
    }

    @Transactional
    public void notifyExpenseActivity(ExpenseAlertPayload payload, UserAlertPreference pref) {
        boolean isHighExpense = pref.isHighExpenseAlertEnabled()
                && payload.amount() != null
                && payload.amount().compareTo(pref.getAlertThreshold()) >= 0;

        boolean shouldTrigger = isHighExpense
                ? pref.isNotifyOnHighExpense()
                : (payload.updated() ? pref.isNotifyOnExpenseUpdate() : pref.isNotifyOnExpenseCreate());

        if (!shouldTrigger) {
            return;
        }

        boolean deliverInApp = pref.isInAppNotificationsEnabled();
        boolean deliverPush = pref.isPushNotificationsEnabled();
        if (!deliverInApp && !deliverPush) {
            return;
        }

        String alertType = isHighExpense
                ? "HIGH_EXPENSE_ALERT"
                : (payload.updated() ? "EXPENSE_UPDATED" : "EXPENSE_CREATED");

        String title = isHighExpense
                ? "High Expense Alert: $" + payload.amount()
                : (payload.updated() ? "Expense Updated: " : "Expense Logged: ") + payload.title();

        String message = isHighExpense
                ? String.format("%s ($%s in %s) exceeded your $%s alert threshold.",
                        payload.title(), payload.amount(), payload.categoryName(), pref.getAlertThreshold())
                : String.format("$%s in %s scheduled for %s.",
                        payload.amount(), payload.categoryName(), payload.expenseDate());

        NotificationSeverity severity = isHighExpense
                ? NotificationSeverity.WARNING
                : (payload.updated() ? NotificationSeverity.INFO : NotificationSeverity.SUCCESS);

        publishNotification(
                payload.userId(),
                alertType,
                title,
                message,
                severity,
                "/my-expenses",
                deliverInApp,
                deliverPush
        );
    }

    @Transactional
    public InAppNotificationResponse sendTestPush(Long userId, UserAlertPreference pref) {
        return publishNotification(
                userId,
                "TEST_PUSH",
                "Test Push & In-App Notification",
                "Real-time push delivery and in-app notification center are active for your account.",
                NotificationSeverity.INFO,
                "/notifications",
                true,
                pref == null || pref.isPushNotificationsEnabled()
        );
    }

    @Transactional(readOnly = true)
    public List<PushSubscriptionResponse> getPushSubscriptions(Long userId) {
        return subscriptionRepository.findAllByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(this::toSubscriptionResponse)
                .toList();
    }

    @Transactional
    public PushSubscriptionResponse registerPushSubscription(Long userId, PushSubscriptionRequest request) {
        String endpoint = request.getEndpoint().trim();
        PushSubscription sub = subscriptionRepository.findByUserIdAndEndpoint(userId, endpoint)
                .orElseGet(PushSubscription::new);

        sub.setUserId(userId);
        sub.setDeviceName(request.getDeviceName().trim());
        sub.setEndpoint(endpoint);
        sub.setUserAgent(request.getUserAgent());
        sub.setPermissionState(request.getPermissionState() != null && !request.getPermissionState().isBlank()
                ? request.getPermissionState().trim()
                : "granted");
        sub.setActive(true);
        sub.setLastUsedAt(Instant.now());

        return toSubscriptionResponse(subscriptionRepository.save(sub));
    }

    @Transactional
    public void removePushSubscription(Long userId, Long subscriptionId) {
        PushSubscription sub = subscriptionRepository.findByIdAndUserId(subscriptionId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Push subscription not found with id: " + subscriptionId));
        subscriptionRepository.delete(sub);
    }

    @Transactional(readOnly = true)
    public long getActivePushSubscriptionCount(Long userId) {
        return subscriptionRepository.countByUserIdAndActiveTrue(userId);
    }

    private void pushToUserStreams(Long userId, InAppNotificationResponse payload) {
        CopyOnWriteArrayList<SseEmitter> emitters = userEmitters.get(userId);
        if (emitters == null || emitters.isEmpty()) {
            return;
        }
        for (SseEmitter emitter : emitters) {
            try {
                emitter.send(SseEmitter.event()
                        .name("notification")
                        .data(payload, MediaType.APPLICATION_JSON));
            } catch (IOException | IllegalStateException ex) {
                log.debug("Removing stale SSE emitter for user {}", userId);
                removeEmitter(userId, emitter);
            }
        }
    }

    private void touchActiveSubscriptions(Long userId) {
        List<PushSubscription> subs = subscriptionRepository.findAllByUserIdOrderByCreatedAtDesc(userId);
        if (subs.isEmpty()) {
            return;
        }
        Instant now = Instant.now();
        for (PushSubscription sub : subs) {
            if (sub.isActive()) {
                sub.setLastUsedAt(now);
            }
        }
        subscriptionRepository.saveAll(subs);
    }

    private void removeEmitter(Long userId, SseEmitter emitter) {
        CopyOnWriteArrayList<SseEmitter> list = userEmitters.get(userId);
        if (list != null) {
            list.remove(emitter);
            if (list.isEmpty()) {
                userEmitters.remove(userId, list);
            }
        }
    }

    private InAppNotificationResponse toResponse(InAppNotification n) {
        return InAppNotificationResponse.builder()
                .id(n.getId())
                .alertType(n.getAlertType())
                .title(n.getTitle())
                .message(n.getMessage())
                .severity(n.getSeverity())
                .actionUrl(n.getActionUrl())
                .read(n.isRead())
                .createdAt(n.getCreatedAt())
                .build();
    }

    private PushSubscriptionResponse toSubscriptionResponse(PushSubscription sub) {
        return PushSubscriptionResponse.builder()
                .id(sub.getId())
                .deviceName(sub.getDeviceName())
                .endpoint(sub.getEndpoint())
                .userAgent(sub.getUserAgent())
                .permissionState(sub.getPermissionState())
                .active(sub.isActive())
                .createdAt(sub.getCreatedAt())
                .lastUsedAt(sub.getLastUsedAt())
                .build();
    }
}
