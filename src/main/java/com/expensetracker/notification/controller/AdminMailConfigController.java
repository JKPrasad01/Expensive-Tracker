package com.expensetracker.notification.controller;

import com.expensetracker.notification.dto.MailAlertLogResponse;
import com.expensetracker.notification.dto.MailConfigRequest;
import com.expensetracker.notification.dto.MailConfigResponse;
import com.expensetracker.notification.service.MailAlertService;
import com.expensetracker.notification.service.MailConfigService;
import com.expensetracker.security.CustomUserDetails;
import com.expensetracker.security.SecurityConstants;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/admin/mail-config")
@PreAuthorize("hasAuthority('" + SecurityConstants.ROLE_ADMIN + "')")
@RequiredArgsConstructor
public class AdminMailConfigController {

    private final MailConfigService mailConfigService;
    private final MailAlertService mailAlertService;

    @GetMapping
    public ResponseEntity<MailConfigResponse> getConfig() {
        return ResponseEntity.ok(mailConfigService.getConfigResponse());
    }

    @PutMapping
    public ResponseEntity<MailConfigResponse> saveConfig(
            @AuthenticationPrincipal CustomUserDetails principal,
            @Valid @RequestBody MailConfigRequest request) {
        return ResponseEntity.ok(mailConfigService.saveConfig(request, principal.getUsername()));
    }

    @PostMapping("/test")
    public ResponseEntity<MailAlertLogResponse> sendTestMail(
            @AuthenticationPrincipal CustomUserDetails principal,
            @RequestBody(required = false) Map<String, String> body) {
        String recipient = body != null ? body.get("recipientEmail") : null;
        return ResponseEntity.ok(mailAlertService.sendTestAlertTo(principal.getUserId(), recipient));
    }
}
