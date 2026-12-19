package com.expensetracker.notification.service;

import com.expensetracker.notification.dto.MailConfigRequest;
import com.expensetracker.notification.dto.MailConfigResponse;
import com.expensetracker.notification.entity.MailProvider;
import com.expensetracker.notification.entity.SystemMailConfig;
import com.expensetracker.notification.repository.SystemMailConfigRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;

@Service
@RequiredArgsConstructor
@Slf4j
public class MailConfigService {

    @FunctionalInterface
    public interface MailDispatcher {
        void send(String recipientEmail, String subject, String body) throws Exception;
    }

    private static final int DEFAULT_PORT = 587;
    private static final String DEFAULT_FROM_NAME = "ExpenseTrack";
    private static final String SMTP_TIMEOUT_MS = "10000";
    private static final Duration HTTP_TIMEOUT = Duration.ofSeconds(15);
    private static final String BREVO_API_URL = "https://api.brevo.com/v3/smtp/email";
    private static final String RESEND_API_URL = "https://api.resend.com/emails";

    private final SystemMailConfigRepository mailConfigRepository;
    private final MailSecretCipher secretCipher;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    @Transactional(readOnly = true)
    public MailConfigResponse getConfigResponse() {
        return mailConfigRepository.findById(SystemMailConfig.SINGLETON_ID)
                .map(this::toResponse)
                .orElseGet(() -> MailConfigResponse.builder()
                        .provider(MailProvider.BREVO_API)
                        .enabled(false)
                        .port(DEFAULT_PORT)
                        .fromName(DEFAULT_FROM_NAME)
                        .smtpAuth(true)
                        .starttlsEnabled(true)
                        .passwordConfigured(false)
                        .apiKeyConfigured(false)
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

        MailProvider provider = request.getProvider() != null ? request.getProvider() : MailProvider.SMTP;
        String host = trimToNull(request.getHost());
        String username = trimToNull(request.getUsername());
        String fromEmail = trimToNull(request.getFromEmail());
        String fromName = trimToNull(request.getFromName());
        Integer port = request.getPort() != null ? request.getPort() : DEFAULT_PORT;

        config.setProvider(provider);
        config.setEnabled(request.isEnabled());
        config.setHost(host);
        config.setPort(port);
        config.setUsername(username);
        config.setFromEmail(fromEmail != null ? fromEmail : (provider == MailProvider.SMTP ? username : null));
        config.setFromName(fromName != null ? fromName : DEFAULT_FROM_NAME);
        config.setSmtpAuth(request.isSmtpAuth());
        config.setStarttlsEnabled(request.isStarttlsEnabled());
        config.setUpdatedBy(updatedBy);

        if (request.isClearPassword()) {
            config.setPasswordEncrypted(null);
        } else if (hasText(request.getPassword())) {
            config.setPasswordEncrypted(secretCipher.encrypt(request.getPassword()));
        }

        if (request.isClearApiKey()) {
            config.setApiKeyEncrypted(null);
        } else if (hasText(request.getApiKey())) {
            config.setApiKeyEncrypted(secretCipher.encrypt(request.getApiKey().trim()));
        }

        validateForProvider(config, provider);

        SystemMailConfig saved = mailConfigRepository.save(config);
        log.info("Updated mail configuration (provider={}, enabled={}) by {}",
                saved.getProvider(), saved.isEnabled(), updatedBy);
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public boolean isSmtpConfigured() {
        return mailConfigRepository.findById(SystemMailConfig.SINGLETON_ID)
                .map(this::isCompleteConfig)
                .orElse(false);
    }

    @Transactional(readOnly = true)
    public Optional<MailDispatcher> buildActiveDispatcher() {
        Optional<SystemMailConfig> opt = mailConfigRepository.findById(SystemMailConfig.SINGLETON_ID);
        if (opt.isEmpty()) {
            return Optional.empty();
        }
        SystemMailConfig config = opt.get();
        if (!isCompleteConfig(config)) {
            return Optional.empty();
        }

        MailProvider provider = resolveProvider(config);
        String fromEmail = hasText(config.getFromEmail())
                ? config.getFromEmail()
                : (hasText(config.getUsername()) ? config.getUsername() : "noreply@localhost");
        String fromName = hasText(config.getFromName()) ? config.getFromName() : DEFAULT_FROM_NAME;

        return switch (provider) {
            case BREVO_API -> {
                String apiKey = secretCipher.decrypt(config.getApiKeyEncrypted());
                yield Optional.of((to, subject, body) -> sendViaBrevo(apiKey, fromEmail, fromName, to, subject, body));
            }
            case RESEND_API -> {
                String apiKey = secretCipher.decrypt(config.getApiKeyEncrypted());
                yield Optional.of((to, subject, body) -> sendViaResend(apiKey, fromEmail, fromName, to, subject, body));
            }
            case SMTP -> {
                JavaMailSenderImpl sender = buildSmtpSender(config);
                yield Optional.of((to, subject, body) -> {
                    SimpleMailMessage message = new SimpleMailMessage();
                    message.setFrom(fromEmail);
                    message.setTo(to);
                    message.setSubject(subject);
                    message.setText(body);
                    sender.send(message);
                });
            }
        };
    }

    private void sendViaBrevo(String apiKey, String fromEmail, String fromName,
                              String to, String subject, String body) throws Exception {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("sender", Map.of("email", fromEmail, "name", fromName));
        payload.put("to", List.of(Map.of("email", to)));
        payload.put("subject", subject);
        payload.put("textContent", body);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(BREVO_API_URL))
                .timeout(HTTP_TIMEOUT)
                .header("api-key", apiKey)
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload), StandardCharsets.UTF_8))
                .build();

        executeHttpSend("Brevo API", request);
    }

    private void sendViaResend(String apiKey, String fromEmail, String fromName,
                               String to, String subject, String body) throws Exception {
        String fromHeader = hasText(fromName) ? fromName + " <" + fromEmail + ">" : fromEmail;
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("from", fromHeader);
        payload.put("to", List.of(to));
        payload.put("subject", subject);
        payload.put("text", body);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(RESEND_API_URL))
                .timeout(HTTP_TIMEOUT)
                .header("Authorization", "Bearer " + apiKey)
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload), StandardCharsets.UTF_8))
                .build();

        executeHttpSend("Resend API", request);
    }

    private void executeHttpSend(String providerLabel, HttpRequest request) throws Exception {
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            String detail = response.body() != null ? response.body().trim() : "";
            if (detail.length() > 350) {
                detail = detail.substring(0, 350);
            }
            throw new IllegalStateException(providerLabel + " returned HTTP " + response.statusCode()
                    + (detail.isEmpty() ? "" : ": " + detail));
        }
    }

    private JavaMailSenderImpl buildSmtpSender(SystemMailConfig config) {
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
        return sender;
    }

    private void validateForProvider(SystemMailConfig config, MailProvider provider) {
        if (!config.isEnabled()) {
            return;
        }
        if (provider == MailProvider.SMTP) {
            if (!hasText(config.getHost())) {
                throw new IllegalArgumentException("SMTP host is required when outgoing email is enabled.");
            }
            if (config.isSmtpAuth() && !hasText(config.getUsername())) {
                throw new IllegalArgumentException("SMTP username is required when SMTP authentication is enabled.");
            }
            if (config.isSmtpAuth() && !hasText(config.getPasswordEncrypted())) {
                throw new IllegalArgumentException("SMTP password is required when SMTP authentication is enabled.");
            }
        } else {
            if (!hasText(config.getFromEmail())) {
                throw new IllegalArgumentException("From Email Address is required for " + provider.name() + ".");
            }
            if (!hasText(config.getApiKeyEncrypted())) {
                throw new IllegalArgumentException("API Key is required for " + provider.name() + ".");
            }
        }
    }

    private boolean isCompleteConfig(SystemMailConfig config) {
        if (!config.isEnabled()) {
            return false;
        }
        MailProvider provider = resolveProvider(config);
        if (provider == MailProvider.SMTP) {
            if (!hasText(config.getHost()) || config.getPort() == null) {
                return false;
            }
            return !config.isSmtpAuth()
                    || (hasText(config.getUsername()) && hasText(config.getPasswordEncrypted()));
        }
        return hasText(config.getFromEmail()) && hasText(config.getApiKeyEncrypted());
    }

    private MailProvider resolveProvider(SystemMailConfig config) {
        return config.getProvider() != null ? config.getProvider() : MailProvider.SMTP;
    }

    private MailConfigResponse toResponse(SystemMailConfig config) {
        return MailConfigResponse.builder()
                .provider(resolveProvider(config))
                .enabled(config.isEnabled())
                .host(config.getHost())
                .port(config.getPort() != null ? config.getPort() : DEFAULT_PORT)
                .username(config.getUsername())
                .passwordConfigured(hasText(config.getPasswordEncrypted()))
                .apiKeyConfigured(hasText(config.getApiKeyEncrypted()))
                .fromEmail(config.getFromEmail())
                .fromName(hasText(config.getFromName()) ? config.getFromName() : DEFAULT_FROM_NAME)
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
