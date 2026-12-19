package com.expensetracker.notification.dto;

import com.expensetracker.notification.entity.MailProvider;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MailConfigRequest {

    private MailProvider provider = MailProvider.SMTP;

    private boolean enabled = true;

    @Size(max = 255, message = "SMTP host must be 255 characters or fewer")
    private String host;

    @Min(value = 1, message = "SMTP port must be between 1 and 65535")
    @Max(value = 65535, message = "SMTP port must be between 1 and 65535")
    private Integer port;

    @Size(max = 255, message = "SMTP username must be 255 characters or fewer")
    private String username;

    @Size(max = 512, message = "SMTP password must be 512 characters or fewer")
    private String password;

    private boolean clearPassword;

    @Email(message = "From email must be a valid email address")
    @Size(max = 255, message = "From email must be 255 characters or fewer")
    private String fromEmail;

    @Size(max = 120, message = "From name must be 120 characters or fewer")
    private String fromName;

    @Size(max = 512, message = "API key must be 512 characters or fewer")
    private String apiKey;

    private boolean clearApiKey;

    private boolean smtpAuth = true;

    private boolean starttlsEnabled = true;
}
