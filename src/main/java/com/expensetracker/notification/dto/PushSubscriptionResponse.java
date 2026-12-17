package com.expensetracker.notification.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PushSubscriptionResponse {
    private Long id;
    private String deviceName;
    private String endpoint;
    private String userAgent;
    private String permissionState;
    private boolean active;
    private Instant createdAt;
    private Instant lastUsedAt;
}
