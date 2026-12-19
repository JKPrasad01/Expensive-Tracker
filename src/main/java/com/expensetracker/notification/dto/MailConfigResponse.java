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
public class MailConfigResponse {
    private boolean enabled;
    private String host;
    private Integer port;
    private String username;
    private boolean passwordConfigured;
    private String fromEmail;
    private boolean smtpAuth;
    private boolean starttlsEnabled;
    private boolean configured;
    private String updatedBy;
    private Instant updatedAt;
}
