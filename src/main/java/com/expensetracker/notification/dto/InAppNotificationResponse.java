package com.expensetracker.notification.dto;

import com.expensetracker.notification.entity.NotificationSeverity;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InAppNotificationResponse {
    private Long id;
    private String alertType;
    private String title;
    private String message;
    private NotificationSeverity severity;
    private String actionUrl;
    private boolean read;
    private Instant createdAt;
}
