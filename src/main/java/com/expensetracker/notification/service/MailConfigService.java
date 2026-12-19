package com.expensetracker.notification.service;

import com.expensetracker.notification.dto.MailConfigRequest;
import com.expensetracker.notification.dto.MailConfigResponse;
import com.expensetracker.notification.entity.SystemMailConfig;
import com.expensetracker.notification.repository.SystemMailConfigRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.Properties;

@Service
@RequiredArgsConstructor
@Slf4j
public class MailConfigService {

    public record ActiveMailSender(JavaMailSender sender, String fromEmail) {
    }

    private static final int DEFAULT_PORT = 587;
    private static final String SMTP_TIMEOUT_MS = "10000";

    private final SystemMailConfigRepository mailConfigRepository;
    private final MailSecretCipher secretCipher;

    @Transactional(readOnly = true)
    public MailConfigResponse getConfigResponse() {
        return mailConfigRepository.findById(SystemMailConfig.SINGLETON_ID)
                .map(this::toResponse)
                .orElseGet(() -> MailConfigResponse.builder()
                        .enabled(false)
                        .port(DEFAULT_PORT)
                        .smtpAuth(true)
                        .starttlsEnabled(true)
                        .passwordConfigured(false)
                        .configured(false)
                        .build());
    }

    @Transactional
    public MailConfigResponse saveConfig(MailConfigRequest request, String updatedBy) {
        SystemMailConfig config = mailConfigRepository.findById(SystemMailConfig.SINGLETON_ID)
                .orElseGet(() -> {
                    SystemMailConfig fresh = new SystemMailConfig();
                    fresh.setId(SystemMailConfig.SINGLETON_ID);
                    return fresh;
                });

        String host = trimToNull(request.getHost());
        String username = trimToNull(request.getUsername());
        String fromEmail = trimToNull(request.getFromEmail());
        Integer port = request.getPort() != null ? request.getPort() : DEFAULT_PORT;

        if (request.isEnabled() && host == null) {
            throw new IllegalArgumentException("SMTP host is required when outgoing email is enabled.");
        }
        if (request.isEnabled() && request.isSmtpAuth() && username == null) {
            throw new IllegalArgumentException("SMTP username is required when SMTP authentication is enabled.");
        }

        config.setEnabled(request.isEnabled());
        config.setHost(host);
        config.setPort(port);
        config.setUsername(username);
        config.setFromEmail(fromEmail != null ? fromEmail : username);
        config.setSmtpAuth(request.isSmtpAuth());
        config.setStarttlsEnabled(request.isStarttlsEnabled());
        config.setUpdatedBy(updatedBy);

        if (request.isClearPassword()) {
            config.setPasswordEncrypted(null);
        } else if (request.getPassword() != null && !request.getPassword().isBlank()) {
            config.setPasswordEncrypted(secretCipher.encrypt(request.getPassword()));
        }

        if (request.isEnabled() && request.isSmtpAuth() && !hasText(config.getPasswordEncrypted())) {
            throw new IllegalArgumentException("SMTP password is required when SMTP authentication is enabled.");
        }

        SystemMailConfig saved = mailConfigRepository.save(config);
        log.info("Updated SMTP mail configuration (enabled={}, host={}, port={}) by {}",
                saved.isEnabled(), saved.getHost(), saved.getPort(), updatedBy);
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public boolean isSmtpConfigured() {
        return mailConfigRepository.findById(SystemMailConfig.SINGLETON_ID)
                .map(this::isCompleteConfig)
                .orElse(false);
    }

    @Transactional(readOnly = true)
    public Optional<ActiveMailSender> buildActiveMailSender() {
        Optional<SystemMailConfig> opt = mailConfigRepository.findById(SystemMailConfig.SINGLETON_ID);
        if (opt.isEmpty()) {
            return Optional.empty();
        }
        SystemMailConfig config = opt.get();
        if (!isCompleteConfig(config)) {
            return Optional.empty();
        }

        JavaMailSenderImpl sender = new JavaMailSenderImpl();
        sender.setHost(config.getHost());
        sender.setPort(config.getPort() != null ? config.getPort() : DEFAULT_PORT);
        sender.setDefaultEncoding("UTF-8");

        if (config.isSmtpAuth()) {
            sender.setUsername(config.getUsername());
            sender.setPassword(secretCipher.decrypt(config.getPasswordEncrypted()));
        }

        Properties props = sender.getJavaMailProperties();
        props.put("mail.transport.protocol", "smtp");
        props.put("mail.smtp.auth", String.valueOf(config.isSmtpAuth()));
        props.put("mail.smtp.starttls.enable", String.valueOf(config.isStarttlsEnabled()));
        if (config.getPort() != null && config.getPort() == 465) {
            props.put("mail.smtp.ssl.enable", "true");
        }
        props.put("mail.smtp.connectiontimeout", SMTP_TIMEOUT_MS);
        props.put("mail.smtp.timeout", SMTP_TIMEOUT_MS);
        props.put("mail.smtp.writetimeout", SMTP_TIMEOUT_MS);

        String resolvedFrom = hasText(config.getFromEmail())
                ? config.getFromEmail()
                : (hasText(config.getUsername()) ? config.getUsername() : "noreply@localhost");

        return Optional.of(new ActiveMailSender(sender, resolvedFrom));
    }

    private boolean isCompleteConfig(SystemMailConfig config) {
        if (!config.isEnabled() || !hasText(config.getHost()) || config.getPort() == null) {
            return false;
        }
        if (config.isSmtpAuth()) {
            return hasText(config.getUsername()) && hasText(config.getPasswordEncrypted());
        }
        return true;
    }

    private MailConfigResponse toResponse(SystemMailConfig config) {
        return MailConfigResponse.builder()
                .enabled(config.isEnabled())
                .host(config.getHost())
                .port(config.getPort())
                .username(config.getUsername())
                .passwordConfigured(hasText(config.getPasswordEncrypted()))
                .fromEmail(config.getFromEmail())
                .smtpAuth(config.isSmtpAuth())
                .starttlsEnabled(config.isStarttlsEnabled())
                .configured(isCompleteConfig(config))
                .updatedBy(config.getUpdatedBy())
                .updatedAt(config.getUpdatedAt())
                .build();
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
