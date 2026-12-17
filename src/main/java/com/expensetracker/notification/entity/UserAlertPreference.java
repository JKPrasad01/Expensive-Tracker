package com.expensetracker.notification.entity;

import com.expensetracker.entity.User;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "user_alert_preference")
@Getter
@Setter
@NoArgsConstructor
public class UserAlertPreference {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private User user;

    @Column(name = "email_notifications_enabled", nullable = false)
    private boolean emailNotificationsEnabled = true;

    @Column(name = "high_expense_alert_enabled", nullable = false)
    private boolean highExpenseAlertEnabled = true;

    @Column(name = "alert_threshold", nullable = false, precision = 12, scale = 2)
    private BigDecimal alertThreshold = new BigDecimal("500.00");

    @Column(name = "weekly_digest_enabled", nullable = false)
    private boolean weeklyDigestEnabled = false;

    @Column(name = "alert_email", length = 255)
    private String alertEmail;

    @Column(name = "in_app_notifications_enabled", nullable = false)
    private boolean inAppNotificationsEnabled = true;

    @Column(name = "push_notifications_enabled", nullable = false)
    private boolean pushNotificationsEnabled = true;

    @Column(name = "notify_on_expense_create", nullable = false)
    private boolean notifyOnExpenseCreate = true;

    @Column(name = "notify_on_expense_update", nullable = false)
    private boolean notifyOnExpenseUpdate = false;

    @Column(name = "notify_on_high_expense", nullable = false)
    private boolean notifyOnHighExpense = true;

    @Column(name = "digest_notification_enabled", nullable = false)
    private boolean digestNotificationEnabled = true;

    @Column(name = "updated_at")
    private Instant updatedAt;

    @PrePersist
    @PreUpdate
    void touch() {
        updatedAt = Instant.now();
    }
}
