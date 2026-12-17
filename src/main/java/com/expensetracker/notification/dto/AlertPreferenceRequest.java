package com.expensetracker.notification.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class AlertPreferenceRequest {
    private boolean emailNotificationsEnabled;
    private boolean highExpenseAlertEnabled;

    @DecimalMin(value = "1.00", message = "Threshold must be at least 1.00")
    private BigDecimal alertThreshold;

    private boolean weeklyDigestEnabled;

    @Email(message = "Invalid alert email format")
    private String alertEmail;

    private Boolean inAppNotificationsEnabled;
    private Boolean pushNotificationsEnabled;
    private Boolean notifyOnExpenseCreate;
    private Boolean notifyOnExpenseUpdate;
    private Boolean notifyOnHighExpense;
    private Boolean digestNotificationEnabled;
}
