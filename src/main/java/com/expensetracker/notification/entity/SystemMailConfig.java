package com.expensetracker.notification.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "system_mail_config")
@Getter
@Setter
@NoArgsConstructor
public class SystemMailConfig {

    public static final Long SINGLETON_ID = 1L;

    @Id
    private Long id = SINGLETON_ID;

    @Enumerated(EnumType.STRING)
    @Column(name = "provider", length = 32)
    private MailProvider provider = MailProvider.SMTP;

    @Column(name = "enabled", nullable = false)
    private boolean enabled = true;

    @Column(name = "host", length = 255)
    private String host;

    @Column(name = "port")
    private Integer port = 587;

    @Column(name = "username", length = 255)
    private String username;

    @Column(name = "password_encrypted", length = 1024)
    private String passwordEncrypted;

    @Column(name = "from_email", length = 255)
    private String fromEmail;

    @Column(name = "from_name", length = 120)
    private String fromName;

    @Column(name = "api_key_encrypted", length = 1024)
    private String apiKeyEncrypted;

    @Column(name = "smtp_auth", nullable = false)
    private boolean smtpAuth = true;

    @Column(name = "starttls_enabled", nullable = false)
    private boolean starttlsEnabled = true;

    @Column(name = "updated_by", length = 255)
    private String updatedBy;

    @Column(name = "updated_at")
    private Instant updatedAt;

    @PrePersist
    @PreUpdate
    void touch() {
        if (id == null) {
            id = SINGLETON_ID;
        }
        updatedAt = Instant.now();
    }
}
