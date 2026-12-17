package com.expensetracker.notification.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class PushSubscriptionRequest {
    @NotBlank(message = "Device name is required")
    @Size(max = 120)
    private String deviceName;

    @NotBlank(message = "Subscription endpoint is required")
    @Size(max = 500)
    private String endpoint;

    @Size(max = 300)
    private String userAgent;

    @Size(max = 30)
    private String permissionState;
}
