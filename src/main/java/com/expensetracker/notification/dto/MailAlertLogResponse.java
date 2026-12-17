package com.expensetracker.notification.dto;

import com.expensetracker.notification.entity.MailAlertStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MailAlertLogResponse {
    private Long id;
    private String recipientEmail;
    private String alertType;
    private String subject;
    private String body;
    private MailAlertStatus status;
    private String errorMessage;
    private Instant createdAt;
}
