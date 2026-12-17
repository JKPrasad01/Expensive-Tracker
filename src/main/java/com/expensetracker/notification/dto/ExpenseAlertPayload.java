package com.expensetracker.notification.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ExpenseAlertPayload(
        Long userId,
        String userFullName,
        String userEmail,
        String title,
        BigDecimal amount,
        String categoryName,
        LocalDate expenseDate,
        boolean updated
) {
}
