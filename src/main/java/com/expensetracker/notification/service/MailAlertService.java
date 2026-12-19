package com.expensetracker.notification.service;

import com.expensetracker.entity.User;
import com.expensetracker.exception.UserNotFoundException;
import com.expensetracker.expense.entity.Expense;
import com.expensetracker.expense.repository.ExpenseRepository;
import com.expensetracker.notification.dto.AlertPreferenceRequest;
import com.expensetracker.notification.dto.AlertPreferenceResponse;
import com.expensetracker.notification.dto.ExpenseAlertPayload;
import com.expensetracker.notification.dto.InAppNotificationResponse;
import com.expensetracker.notification.dto.MailAlertLogResponse;
import com.expensetracker.notification.entity.MailAlertLog;
import com.expensetracker.notification.entity.MailAlertStatus;
import com.expensetracker.notification.entity.NotificationSeverity;
import com.expensetracker.notification.entity.UserAlertPreference;
import com.expensetracker.notification.repository.MailAlertLogRepository;
import com.expensetracker.notification.repository.UserAlertPreferenceRepository;
import com.expensetracker.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class MailAlertService {

    private static final BigDecimal DEFAULT_THRESHOLD = new BigDecimal("500.00");

    private final UserAlertPreferenceRepository preferenceRepository;
    private final MailAlertLogRepository alertLogRepository;
    private final UserRepository userRepository;
    private final ExpenseRepository expenseRepository;
    private final MailConfigService mailConfigService;
    private final NotificationCenterService notificationCenterService;

    @Transactional
    public AlertPreferenceResponse getPreferences(Long userId) {
        UserAlertPreference pref = getOrCreatePreference(userId);
        return toResponse(pref);
    }

    @Transactional
    public AlertPreferenceResponse updatePreferences(Long userId, AlertPreferenceRequest request) {
        UserAlertPreference pref = getOrCreatePreference(userId);
        pref.setEmailNotificationsEnabled(request.isEmailNotificationsEnabled());
        pref.setHighExpenseAlertEnabled(request.isHighExpenseAlertEnabled());
        pref.setAlertThreshold(request.getAlertThreshold() != null ? request.getAlertThreshold() : DEFAULT_THRESHOLD);
        pref.setWeeklyDigestEnabled(request.isWeeklyDigestEnabled());

        String cleanEmail = request.getAlertEmail() != null && !request.getAlertEmail().isBlank()
                ? request.getAlertEmail().trim()
                : pref.getUser().getEmail();
        pref.setAlertEmail(cleanEmail);

        if (request.getInAppNotificationsEnabled() != null) {
            pref.setInAppNotificationsEnabled(request.getInAppNotificationsEnabled());
        }
        if (request.getPushNotificationsEnabled() != null) {
            pref.setPushNotificationsEnabled(request.getPushNotificationsEnabled());
        }
        if (request.getNotifyOnExpenseCreate() != null) {
            pref.setNotifyOnExpenseCreate(request.getNotifyOnExpenseCreate());
        }
        if (request.getNotifyOnExpenseUpdate() != null) {
            pref.setNotifyOnExpenseUpdate(request.getNotifyOnExpenseUpdate());
        }
        if (request.getNotifyOnHighExpense() != null) {
            pref.setNotifyOnHighExpense(request.getNotifyOnHighExpense());
        }
        if (request.getDigestNotificationEnabled() != null) {
            pref.setDigestNotificationEnabled(request.getDigestNotificationEnabled());
        }

        UserAlertPreference saved = preferenceRepository.save(pref);
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<MailAlertLogResponse> getAlertLogs(Long userId) {
        return alertLogRepository.findTop50ByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(this::toLogResponse)
                .toList();
    }

    @Async
    @Transactional
    public void sendExpenseCreatedAlert(ExpenseAlertPayload payload) {
        UserAlertPreference pref = getOrCreatePreference(payload.userId());
        notificationCenterService.notifyExpenseActivity(payload, pref);

        String recipient = resolveRecipient(pref, payload.userEmail());

        boolean isHighExpense = pref.isHighExpenseAlertEnabled()
                && payload.amount() != null
                && payload.amount().compareTo(pref.getAlertThreshold()) >= 0;

        if (!pref.isEmailNotificationsEnabled() && !isHighExpense) {
            return;
        }
        if (payload.updated() && !pref.isNotifyOnExpenseUpdate() && !isHighExpense) {
            return;
        }

        String alertType = isHighExpense
                ? "HIGH_EXPENSE_ALERT"
                : (payload.updated() ? "EXPENSE_UPDATED" : "EXPENSE_CREATED");
        String subject = isHighExpense
                ? "[ExpenseTrack Alert] High Expense Logged: $" + payload.amount() + " (" + payload.title() + ")"
                : (payload.updated()
                        ? "[ExpenseTrack] Expense Updated: " + payload.title()
                        : "[ExpenseTrack] New Expense Logged: " + payload.title());

        String body = """
                Hello %s,

                %s in your ExpenseTrack account:

                - Title: %s
                - Category: %s
                - Amount: $%s
                - Date: %s
                %s
                Regards,
                ExpenseTrack Alerts
                """.formatted(
                payload.userFullName(),
                payload.updated() ? "An expense was updated" : "A new expense was recorded",
                payload.title(),
                payload.categoryName(),
                payload.amount(),
                payload.expenseDate(),
                isHighExpense
                        ? "\nNote: This expense met or exceeded your alert threshold of $" + pref.getAlertThreshold() + ".\n"
                        : ""
        );

        dispatchAndLog(payload.userId(), recipient, alertType, subject, body);
    }

    @Transactional
    public InAppNotificationResponse triggerTestPush(Long userId) {
        UserAlertPreference pref = getOrCreatePreference(userId);
        return notificationCenterService.sendTestPush(userId, pref);
    }

    @Transactional
    public MailAlertLogResponse sendTestAlert(Long userId) {
        return sendTestAlertTo(userId, null);
    }

    @Transactional
    public MailAlertLogResponse sendTestAlertTo(Long userId, String overrideRecipient) {
        UserAlertPreference pref = getOrCreatePreference(userId);
        User user = pref.getUser();
        String recipient = overrideRecipient != null && !overrideRecipient.isBlank()
                ? overrideRecipient.trim()
                : resolveRecipient(pref, user.getEmail());

        String subject = "[ExpenseTrack] Test Mail Alert";
        String body = """
                Hello %s,

                This is a test email alert from ExpenseTrack.
                Your email notifications are %s, and your high-expense alert threshold is $%s.

                Regards,
                ExpenseTrack Alerts
                """.formatted(
                user.getFullName(),
                pref.isEmailNotificationsEnabled() ? "ENABLED" : "DISABLED",
                pref.getAlertThreshold()
        );

        MailAlertLog saved = dispatchAndLog(userId, recipient, "TEST_ALERT", subject, body);
        return toLogResponse(saved);
    }

    @Transactional
    public MailAlertLogResponse sendWeeklyDigestForUser(Long userId) {
        UserAlertPreference pref = getOrCreatePreference(userId);
        User user = pref.getUser();
        String recipient = resolveRecipient(pref, user.getEmail());

        LocalDate weekAgo = LocalDate.now().minusDays(7);
        List<Expense> recent = expenseRepository.findAllByUserIdWithDetails(userId).stream()
                .filter(e -> e.getExpenseDate() != null && !e.getExpenseDate().isBefore(weekAgo))
                .toList();

        BigDecimal weeklyTotal = recent.stream()
                .map(Expense::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        String subject = "[ExpenseTrack] Weekly Expense Digest ($" + weeklyTotal + ")";
        String body = """
                Hello %s,

                Here is your ExpenseTrack summary for the last 7 days (%s to %s):

                - Expenses Logged: %d
                - Total Spend: $%s

                Regards,
                ExpenseTrack Alerts
                """.formatted(user.getFullName(), weekAgo, LocalDate.now(), recent.size(), weeklyTotal);

        MailAlertLog saved = dispatchAndLog(userId, recipient, "WEEKLY_DIGEST", subject, body);
        if (pref.isDigestNotificationEnabled() && (pref.isInAppNotificationsEnabled() || pref.isPushNotificationsEnabled())) {
            notificationCenterService.publishNotification(
                    userId,
                    "WEEKLY_DIGEST",
                    "Weekly Expense Digest Ready",
                    String.format("%d expense(s) totaling $%s in the last 7 days.", recent.size(), weeklyTotal),
                    NotificationSeverity.INFO,
                    "/dashboard",
                    pref.isInAppNotificationsEnabled(),
                    pref.isPushNotificationsEnabled()
            );
        }
        return toLogResponse(saved);
    }

    @Scheduled(cron = "0 0 9 * * MON")
    @Transactional
    public void runScheduledWeeklyDigests() {
        List<UserAlertPreference> subscribers = preferenceRepository.findAllWithWeeklyDigestEnabled();
        for (UserAlertPreference pref : subscribers) {
            try {
                sendWeeklyDigestForUser(pref.getUser().getId());
            } catch (Exception ex) {
                log.error("Failed scheduled weekly digest for user {}", pref.getUser().getId(), ex);
            }
        }
    }

    private MailAlertLog dispatchAndLog(Long userId, String recipient, String alertType, String subject, String body) {
        MailAlertLog entry = new MailAlertLog();
        entry.setUserId(userId);
        entry.setRecipientEmail(recipient);
        entry.setAlertType(alertType);
        entry.setSubject(subject);
        entry.setBody(body);

        Optional<MailConfigService.ActiveMailSender> activeSenderOpt;
        try {
            activeSenderOpt = mailConfigService.buildActiveMailSender();
        } catch (Exception ex) {
            entry.setStatus(MailAlertStatus.FAILED);
            String msg = ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName();
            entry.setErrorMessage(msg.length() > 490 ? msg.substring(0, 490) : msg);
            log.warn("Failed to build SMTP mail sender for alert [{}]: {}", alertType, msg);
            return alertLogRepository.save(entry);
        }

        if (activeSenderOpt.isEmpty()) {
            entry.setStatus(MailAlertStatus.SIMULATED_NO_SMTP);
            entry.setErrorMessage("SMTP mail server is not configured. An administrator can configure it in Settings > Mail Server Configuration.");
            log.info("Simulated mail alert [{}] to {}: {}", alertType, recipient, subject);
            return alertLogRepository.save(entry);
        }

        try {
            MailConfigService.ActiveMailSender active = activeSenderOpt.get();
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(active.fromEmail());
            message.setTo(recipient);
            message.setSubject(subject);
            message.setText(body);
            active.sender().send(message);

            entry.setStatus(MailAlertStatus.SENT);
            log.info("Sent mail alert [{}] to {}", alertType, recipient);
        } catch (Exception ex) {
            entry.setStatus(MailAlertStatus.FAILED);
            String msg = ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName();
            entry.setErrorMessage(msg.length() > 490 ? msg.substring(0, 490) : msg);
            log.warn("Failed to send mail alert [{}] to {}: {}", alertType, recipient, msg);
        }

        return alertLogRepository.save(entry);
    }

    private UserAlertPreference getOrCreatePreference(Long userId) {
        return preferenceRepository.findByUserId(userId).orElseGet(() -> {
            User user = userRepository.findById(userId)
                    .orElseThrow(() -> new UserNotFoundException("User not found with id: " + userId));
            UserAlertPreference pref = new UserAlertPreference();
            pref.setUser(user);
            pref.setAlertEmail(user.getEmail());
            return preferenceRepository.save(pref);
        });
    }

    private String resolveRecipient(UserAlertPreference pref, String fallbackEmail) {
        return pref.getAlertEmail() != null && !pref.getAlertEmail().isBlank()
                ? pref.getAlertEmail()
                : fallbackEmail;
    }

    private boolean isSmtpConfigured() {
        return mailConfigService.isSmtpConfigured();
    }

    private AlertPreferenceResponse toResponse(UserAlertPreference pref) {
        return AlertPreferenceResponse.builder()
                .emailNotificationsEnabled(pref.isEmailNotificationsEnabled())
                .highExpenseAlertEnabled(pref.isHighExpenseAlertEnabled())
                .alertThreshold(pref.getAlertThreshold())
                .weeklyDigestEnabled(pref.isWeeklyDigestEnabled())
                .alertEmail(resolveRecipient(pref, pref.getUser().getEmail()))
                .smtpConfigured(isSmtpConfigured())
                .inAppNotificationsEnabled(pref.isInAppNotificationsEnabled())
                .pushNotificationsEnabled(pref.isPushNotificationsEnabled())
                .notifyOnExpenseCreate(pref.isNotifyOnExpenseCreate())
                .notifyOnExpenseUpdate(pref.isNotifyOnExpenseUpdate())
                .notifyOnHighExpense(pref.isNotifyOnHighExpense())
                .digestNotificationEnabled(pref.isDigestNotificationEnabled())
                .pushSubscriptionCount(notificationCenterService.getActivePushSubscriptionCount(pref.getUser().getId()))
                .build();
    }

    private MailAlertLogResponse toLogResponse(MailAlertLog logEntry) {
        return MailAlertLogResponse.builder()
                .id(logEntry.getId())
                .recipientEmail(logEntry.getRecipientEmail())
                .alertType(logEntry.getAlertType())
                .subject(logEntry.getSubject())
                .body(logEntry.getBody())
                .status(logEntry.getStatus())
                .errorMessage(logEntry.getErrorMessage())
                .createdAt(logEntry.getCreatedAt())
                .build();
    }
}
