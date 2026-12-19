package com.expensetracker.auth.service;

import com.expensetracker.auth.entity.EmailOtp;
import com.expensetracker.auth.entity.OtpPurpose;
import com.expensetracker.auth.repository.EmailOtpRepository;
import com.expensetracker.exception.RateLimitExceededException;
import com.expensetracker.notification.service.MailConfigService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class EmailOtpService {

    private static final Duration OTP_TTL = Duration.ofMinutes(10);
    private static final Duration RESEND_COOLDOWN = Duration.ofSeconds(60);
    private static final int MAX_ATTEMPTS = 5;

    private final EmailOtpRepository otpRepository;
    private final MailConfigService mailConfigService;
    private final SecureRandom secureRandom = new SecureRandom();

    public void ensureMailConfigured() {
        if (!mailConfigService.isSmtpConfigured()) {
            throw new IllegalStateException(
                    "Email delivery is not configured. An administrator must configure Mail Server Settings first.");
        }
    }

    @Transactional
    public void generateAndSendOtp(String rawEmail, OtpPurpose purpose, String recipientName) {
        String email = normalizeEmail(rawEmail);
        MailConfigService.MailDispatcher dispatcher = mailConfigService.buildActiveDispatcher()
                .orElseThrow(() -> new IllegalStateException(
                        "Email delivery is not configured. An administrator must configure Mail Server Settings first."));

        Optional<EmailOtp> latestOpt = otpRepository.findTopByEmailAndPurposeOrderByCreatedAtDesc(email, purpose);
        if (latestOpt.isPresent()) {
            Instant nextAllowed = latestOpt.get().getCreatedAt().plus(RESEND_COOLDOWN);
            Instant now = Instant.now();
            if (now.isBefore(nextAllowed)) {
                long secondsLeft = Math.max(1, Duration.between(now, nextAllowed).toSeconds());
                throw new RateLimitExceededException(
                        "Please wait " + secondsLeft + " seconds before requesting another verification code.");
            }
        }

        // Invalidate any previous unconsumed OTP for this email & purpose
        otpRepository.findTopByEmailAndPurposeAndConsumedFalseOrderByCreatedAtDesc(email, purpose)
                .ifPresent(prev -> {
                    prev.setConsumed(true);
                    otpRepository.save(prev);
                });

        String otp = String.format("%06d", secureRandom.nextInt(1_000_000));
        EmailOtp entity = new EmailOtp();
        entity.setEmail(email);
        entity.setPurpose(purpose);
        entity.setOtpHash(hashOtp(email, purpose, otp));
        entity.setExpiresAt(Instant.now().plus(OTP_TTL));
        entity.setConsumed(false);
        entity.setAttempts(0);
        otpRepository.save(entity);

        String displayName = (recipientName != null && !recipientName.isBlank()) ? recipientName.trim() : "there";
        String subject = purpose == OtpPurpose.EMAIL_VERIFICATION
                ? "[ExpenseTrack] Verify your email address"
                : "[ExpenseTrack] Password reset verification code";
        String actionText = purpose == OtpPurpose.EMAIL_VERIFICATION
                ? "Use the verification code below to verify your email address and complete your ExpenseTrack registration:"
                : "Use the verification code below to reset your ExpenseTrack password:";

        String body = """
                Hello %s,

                %s

                Verification Code: %s

                This code expires in 10 minutes. If you did not request this, you can safely ignore this email.

                Regards,
                ExpenseTrack
                """.formatted(displayName, actionText, otp);

        try {
            dispatcher.send(email, subject, body);
            log.info("Sent {} OTP email to {}", purpose, email);
        } catch (Exception ex) {
            String msg = ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName();
            log.warn("Failed to send {} OTP email to {}: {}", purpose, email, msg);
            throw new IllegalStateException("Failed to send verification email. Please try again later.");
        }
    }

    @Transactional(noRollbackFor = IllegalArgumentException.class)
    public void verifyAndConsume(String rawEmail, OtpPurpose purpose, String rawOtp) {
        if (rawOtp == null || rawOtp.isBlank()) {
            throw new IllegalArgumentException("Please enter the 6-digit verification code sent to your email.");
        }
        String otp = rawOtp.trim();
        if (!otp.matches("^[0-9]{6}$")) {
            throw new IllegalArgumentException("Verification code must be exactly 6 digits.");
        }

        String email = normalizeEmail(rawEmail);
        EmailOtp entity = otpRepository.findTopByEmailAndPurposeAndConsumedFalseOrderByCreatedAtDesc(email, purpose)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Invalid or expired verification code. Please request a new code."));

        if (Instant.now().isAfter(entity.getExpiresAt())) {
            entity.setConsumed(true);
            otpRepository.save(entity);
            throw new IllegalArgumentException("Verification code has expired. Please request a new code.");
        }

        if (entity.getAttempts() >= MAX_ATTEMPTS) {
            entity.setConsumed(true);
            otpRepository.save(entity);
            throw new IllegalArgumentException("Too many incorrect attempts. Please request a new code.");
        }

        String expectedHash = entity.getOtpHash();
        String providedHash = hashOtp(email, purpose, otp);
        boolean matches = MessageDigest.isEqual(
                expectedHash.getBytes(StandardCharsets.UTF_8),
                providedHash.getBytes(StandardCharsets.UTF_8));

        if (!matches) {
            int nextAttempts = entity.getAttempts() + 1;
            entity.setAttempts(nextAttempts);
            if (nextAttempts >= MAX_ATTEMPTS) {
                entity.setConsumed(true);
            }
            otpRepository.save(entity);
            throw new IllegalArgumentException(
                    nextAttempts >= MAX_ATTEMPTS
                            ? "Too many incorrect attempts. Please request a new code."
                            : "Incorrect verification code. Please try again.");
        }

        entity.setConsumed(true);
        otpRepository.save(entity);
    }

    private String hashOtp(String email, OtpPurpose purpose, String otp) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            String input = email + ":" + purpose.name() + ":" + otp;
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to hash verification code", ex);
        }
    }

    private String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase();
    }
}
