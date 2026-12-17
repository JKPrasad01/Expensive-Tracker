package com.expensetracker.notification.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AlertPreferenceResponse {
    private boolean emailNotificationsEnabled;
    private boolean highExpenseAlertEnabled;
    private BigDecimal alertThreshold;
    private boolean weeklyDigestEnabled;
    private String alertEmail;
    private boolean smtpConfigured;
    private boolean inAppNotificationsEnabled;
    private boolean pushNotificationsEnabled;
    private boolean notifyOnExpenseCreate;
    private boolean notifyOnExpenseUpdate;
    private boolean notifyOnHighExpense;
    private boolean digestNotificationEnabled;
    private long pushSubscriptionCount;
}
