package com.expensetracker.notification.controller;

import com.expensetracker.notification.dto.AlertPreferenceRequest;
import com.expensetracker.notification.dto.AlertPreferenceResponse;
import com.expensetracker.notification.dto.MailAlertLogResponse;
import com.expensetracker.notification.service.MailAlertService;
import com.expensetracker.security.CustomUserDetails;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/alerts")
@RequiredArgsConstructor
public class AlertController {

    private final MailAlertService mailAlertService;

    @GetMapping("/preferences")
    public ResponseEntity<AlertPreferenceResponse> getPreferences(
            @AuthenticationPrincipal CustomUserDetails principal) {
        return ResponseEntity.ok(mailAlertService.getPreferences(principal.getUserId()));
    }

    @PutMapping("/preferences")
    public ResponseEntity<AlertPreferenceResponse> updatePreferences(
            @AuthenticationPrincipal CustomUserDetails principal,
            @Valid @RequestBody AlertPreferenceRequest request) {
        return ResponseEntity.ok(mailAlertService.updatePreferences(principal.getUserId(), request));
    }

    @PostMapping("/test")
    public ResponseEntity<MailAlertLogResponse> sendTestAlert(
            @AuthenticationPrincipal CustomUserDetails principal) {
        return ResponseEntity.ok(mailAlertService.sendTestAlert(principal.getUserId()));
    }

    @PostMapping("/digest")
    public ResponseEntity<MailAlertLogResponse> sendWeeklyDigest(
            @AuthenticationPrincipal CustomUserDetails principal) {
        return ResponseEntity.ok(mailAlertService.sendWeeklyDigestForUser(principal.getUserId()));
    }

    @GetMapping("/logs")
    public ResponseEntity<List<MailAlertLogResponse>> getAlertLogs(
            @AuthenticationPrincipal CustomUserDetails principal) {
        return ResponseEntity.ok(mailAlertService.getAlertLogs(principal.getUserId()));
    }
}
