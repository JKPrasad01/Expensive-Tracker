package com.expensetracker.notification.dto;

import com.expensetracker.notification.entity.MailProvider;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MailConfigResponse {
    private MailProvider provider;
    private boolean enabled;
    private String host;
    private Integer port;
    private String username;
    private boolean passwordConfigured;
    private boolean apiKeyConfigured;
    private String fromEmail;
    private String fromName;
    private boolean smtpAuth;
    private boolean starttlsEnabled;
    private boolean configured;
    private String updatedBy;
    private Instant updatedAt;
}
