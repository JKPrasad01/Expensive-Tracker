package com.expensetracker.notification.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

@Entity
@Table(name = "push_subscription", indexes = {
        @Index(name = "idx_push_sub_user", columnList = "user_id")
}, uniqueConstraints = {
        @UniqueConstraint(name = "uk_push_sub_user_endpoint", columnNames = {"user_id", "endpoint"})
})
@Getter
@Setter
@NoArgsConstructor
public class PushSubscription {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "device_name", nullable = false, length = 120)
    private String deviceName;

    @Column(name = "endpoint", nullable = false, length = 500)
    private String endpoint;

    @Column(name = "user_agent", length = 300)
    private String userAgent;

    @Column(name = "permission_state", nullable = false, length = 30)
    private String permissionState = "granted";

    @Column(name = "active", nullable = false)
    private boolean active = true;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "last_used_at")
    private Instant lastUsedAt;
}
